using System.Data;
using System.Data.SqlClient;
using System.Text.Json;

namespace DndServer.Dal
{
    /// <summary>
    /// Starting equipment from the character creator (#228). The packages a character was made with are in its build
    /// (classEquipment, backgroundEquipment) and the level 1 rules list each package's items (docs/rules-data.md,
    /// "Starting equipment items"). When the character first joins a campaign, <see cref="Give"/> makes those items,
    /// held by the character and owned by the campaign's GM, as GM-made items are.
    /// </summary>
    public static class StartingEquipmentSql
    {
        /// <summary>Inventory.Category values.</summary>
        private const int Weapon = 1, Armour = 2, Gear = 5;

        /// <summary>One item to make.</summary>
        public record StartingItem(string Name, string Description, string? Detail, int Category, int Quantity,
            string? Damage, string? Properties, int? ArmorClass);

        /// <summary>
        /// Makes the character's starting items if it has a build, is owned by <paramref name="userId"/>, is in a
        /// campaign and hasn't had them yet, then marks them given. Runs in the caller's transaction (the join), and
        /// locks the build row so two joins at once can't both make them. Returns how many items it made.
        /// </summary>
        public static int Give(SqlConnection conn, SqlTransaction transaction, int userId, int characterId, long updateTime)
        {
            string rulesVersion, classKey, backgroundKey, buildJson;
            int campaignId, gmId;
            using (var cmd = new SqlCommand(@"SELECT B.RulesVersion, B.ClassKey, B.BackgroundKey, B.BuildJson, P.CampaignId, C.UserId
FROM DndDb.dbo.CharacterBuild AS B WITH (UPDLOCK, HOLDLOCK)
JOIN DndDb.dbo.PlayerCharacterName AS P ON P.Id = B.CharacterId
JOIN DndDb.dbo.CampaignName AS C ON C.Id = P.CampaignId
WHERE B.CharacterId = @c AND P.UserId = @u AND B.StartingEquipmentGiven = 0", conn, transaction))
            {
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
                cmd.Parameters.Add("@u", SqlDbType.Int).Value = userId;
                using var reader = cmd.ExecuteReader();
                if (!reader.Read()) return 0;
                rulesVersion = reader.GetString(0);
                classKey = reader.GetString(1);
                backgroundKey = reader.GetString(2);
                buildJson = reader.GetString(3);
                campaignId = reader.GetInt32(4);
                gmId = reader.GetInt32(5);
            }

            var rules = loadRules(conn, transaction, rulesVersion, classKey, backgroundKey);
            var items = Resolve(buildJson, rules.classData, rules.backgroundData, rules.tools, rules.equipment);
            foreach (var item in items)
            {
                insert(conn, transaction, item, gmId, campaignId, characterId, updateTime);
            }

            using (var cmd = new SqlCommand("UPDATE DndDb.dbo.CharacterBuild SET StartingEquipmentGiven = 1 WHERE CharacterId = @c", conn, transaction))
            {
                cmd.Parameters.Add("@c", SqlDbType.Int).Value = characterId;
                cmd.ExecuteNonQuery();
            }
            return items.Count;
        }

        /// <summary>
        /// The items of the character's chosen class and background packages. <paramref name="tools"/> maps a tool key
        /// to its equipment key; <paramref name="equipment"/> maps an equipment key to (name, DataJson). An item whose
        /// entry is missing is still made, as plain gear named after its key, so nothing the player chose is lost.
        /// </summary>
        public static List<StartingItem> Resolve(string buildJson, string? classData, string? backgroundData,
            IReadOnlyDictionary<string, string> tools, IReadOnlyDictionary<string, (string name, string data)> equipment)
        {
            var result = new List<StartingItem>();
            using var build = JsonDocument.Parse(buildJson);
            var b = build.RootElement;
            string? classTool = firstString(b, "classTools");
            string? backgroundTool = str(b, "backgroundTool");

            foreach (var (data, packageField) in new[] { (classData, "classEquipment"), (backgroundData, "backgroundEquipment") })
            {
                var packageKey = str(b, packageField);
                if (data == null || string.IsNullOrEmpty(packageKey)) continue;
                using var doc = JsonDocument.Parse(data);
                if (!doc.RootElement.TryGetProperty("equipment", out var packages) || packages.ValueKind != JsonValueKind.Array) continue;
                foreach (var package in packages.EnumerateArray())
                {
                    if (str(package, "key") != packageKey) continue;
                    if (!package.TryGetProperty("items", out var items) || items.ValueKind != JsonValueKind.Array) break;
                    foreach (var entry in items.EnumerateArray())
                    {
                        var item = resolveOne(entry, classTool, backgroundTool, tools, equipment);
                        if (item != null) result.Add(item);
                    }
                    break;
                }
            }
            return result;
        }

        private static StartingItem? resolveOne(JsonElement entry, string? classTool, string? backgroundTool,
            IReadOnlyDictionary<string, string> tools, IReadOnlyDictionary<string, (string name, string data)> equipment)
        {
            int quantity = entry.TryGetProperty("quantity", out var q) && q.TryGetInt32(out var n) ? Math.Clamp(n, 1, 9999) : 1;
            string? key = str(entry, "key");
            string? name = str(entry, "name");

            var chosen = str(entry, "chosenTool");
            if (chosen != null)
            {
                var tool = chosen == "background" ? backgroundTool : classTool;
                if (string.IsNullOrEmpty(tool)) return null; // nothing was chosen: nothing to make
                key = tools.TryGetValue(tool, out var equipmentKey) ? equipmentKey : tool;
            }

            if (key == null)
            {
                // A placeholder: no single SRD entry (e.g. a Holy Symbol).
                return string.IsNullOrWhiteSpace(name) ? null
                    : new StartingItem(name, str(entry, "description") ?? "", null, Gear, quantity, null, null, null);
            }

            if (!equipment.TryGetValue(key, out var found))
            {
                DbSettings.Log.LogWarning("Starting equipment {Key} isn't in the equipment rules; making a plain item", key);
                return new StartingItem(name ?? titleCase(key), "", null, Gear, quantity, null, null, null);
            }

            using var doc = JsonDocument.Parse(found.data);
            var d = doc.RootElement;
            var categories = d.TryGetProperty("categories", out var cats) && cats.ValueKind == JsonValueKind.Array
                ? cats.EnumerateArray().Where(c => c.ValueKind == JsonValueKind.String).Select(c => c.GetString()!).ToList()
                : new List<string>();
            int category = categories.Contains("Weapons") ? Weapon : categories.Contains("Armor") ? Armour : Gear;

            string? damage = category == Weapon ? str(d, "damage") : null;
            string? properties = null;
            if (category == Weapon && d.TryGetProperty("properties", out var props) && props.ValueKind == JsonValueKind.Array)
            {
                properties = string.Join(", ", props.EnumerateArray().Where(p => p.ValueKind == JsonValueKind.String).Select(p => p.GetString()));
            }
            int? armorClass = category == Armour && d.TryGetProperty("armorClass", out var ac) && ac.TryGetProperty("base", out var acBase)
                && acBase.TryGetInt32(out var acValue) ? acValue : null;

            var detail = new List<string>();
            if (str(d, "description") is { Length: > 0 } description) detail.Add(description);
            if (d.TryGetProperty("contents", out var contents) && contents.ValueKind == JsonValueKind.Array)
            {
                var lines = contents.EnumerateArray().Select(c =>
                {
                    var count = c.TryGetProperty("quantity", out var cq) && cq.TryGetInt32(out var cn) ? cn : 1;
                    var cname = str(c, "name") ?? str(c, "key") ?? "";
                    return count > 1 ? $"{count} × {cname}" : cname;
                });
                detail.Add("Contains: " + string.Join(", ", lines) + ".");
            }

            return new StartingItem(name ?? found.name, str(d, "line") ?? "", detail.Count == 0 ? null : string.Join("\n\n", detail),
                category, quantity, damage, string.IsNullOrEmpty(properties) ? null : properties, armorClass);
        }

        private static (string? classData, string? backgroundData, Dictionary<string, string> tools, Dictionary<string, (string name, string data)> equipment)
            loadRules(SqlConnection conn, SqlTransaction transaction, string rulesVersion, string classKey, string backgroundKey)
        {
            string? classData = null, backgroundData = null;
            var tools = new Dictionary<string, string>();
            using (var cmd = new SqlCommand(@"SELECT Kind, EntryKey, DataJson FROM DndDb.dbo.RulesEntry
WHERE RulesVersion = @v AND ((Kind = 'class' AND EntryKey = @cls) OR (Kind = 'background' AND EntryKey = @bg) OR Kind = 'tool')", conn, transaction))
            {
                cmd.Parameters.Add("@v", SqlDbType.VarChar, 20).Value = rulesVersion;
                cmd.Parameters.Add("@cls", SqlDbType.VarChar, 100).Value = classKey;
                cmd.Parameters.Add("@bg", SqlDbType.VarChar, 100).Value = backgroundKey;
                using var reader = cmd.ExecuteReader();
                while (reader.Read())
                {
                    var kind = reader.GetString(0);
                    var data = reader.GetString(2);
                    if (kind == "class") classData = data;
                    else if (kind == "background") backgroundData = data;
                    else
                    {
                        using var doc = JsonDocument.Parse(data);
                        if (str(doc.RootElement, "equipment") is { } equipmentKey) tools[reader.GetString(1)] = equipmentKey;
                    }
                }
            }

            // Only the equipment entries these packages name.
            var keys = new HashSet<string>(tools.Values);
            foreach (var data in new[] { classData, backgroundData })
            {
                if (data == null) continue;
                using var doc = JsonDocument.Parse(data);
                if (!doc.RootElement.TryGetProperty("equipment", out var packages) || packages.ValueKind != JsonValueKind.Array) continue;
                foreach (var package in packages.EnumerateArray())
                {
                    if (!package.TryGetProperty("items", out var items) || items.ValueKind != JsonValueKind.Array) continue;
                    foreach (var entry in items.EnumerateArray())
                    {
                        if (str(entry, "key") is { } key) keys.Add(key);
                    }
                }
            }

            var equipment = new Dictionary<string, (string name, string data)>();
            if (keys.Count > 0)
            {
                using var cmd = new SqlCommand(@"SELECT EntryKey, Name, DataJson FROM DndDb.dbo.RulesEntry
WHERE RulesVersion = @v AND Kind = 'equipment' AND EntryKey IN (SELECT value FROM OPENJSON(@keys))", conn, transaction);
                cmd.Parameters.Add("@v", SqlDbType.VarChar, 20).Value = rulesVersion;
                cmd.Parameters.Add("@keys", SqlDbType.NVarChar, -1).Value = JsonSerializer.Serialize(keys);
                using var reader = cmd.ExecuteReader();
                while (reader.Read()) equipment[reader.GetString(0)] = (reader.GetString(1), reader.GetString(2));
            }
            return (classData, backgroundData, tools, equipment);
        }

        private static void insert(SqlConnection conn, SqlTransaction transaction, StartingItem item, int gmId, int campaignId, int characterId, long updateTime)
        {
            using var cmd = new SqlCommand(@"INSERT INTO DndDb.dbo.Inventory
    (UserId, CampaignId, PlayerId, ItemName, Description, Detail, UpdateTime, ItemType, " + InventorySql.DetailColumns + @", IsLibrary, LibraryItemId)
VALUES (@u, @c, @p, @name, @description, @detail, @t, 0,
    NULL, 1, @category, NULL, 0, @quantity, NULL, NULL, 0, @damage, @properties, @ac, 0, NULL, 0,
    0, NULL)", conn, transaction);
            cmd.Parameters.Add("@u", SqlDbType.Int).Value = gmId;
            cmd.Parameters.Add("@c", SqlDbType.Int).Value = campaignId;
            cmd.Parameters.Add("@p", SqlDbType.Int).Value = characterId;
            cmd.Parameters.Add("@name", SqlDbType.VarChar, 255).Value = trim(item.Name, 255);
            cmd.Parameters.Add("@description", SqlDbType.VarChar, 255).Value = trim(item.Description, 255);
            cmd.Parameters.Add("@detail", SqlDbType.VarChar, -1).Value = (object?)item.Detail ?? DBNull.Value;
            cmd.Parameters.Add("@t", SqlDbType.BigInt).Value = updateTime;
            cmd.Parameters.Add("@category", SqlDbType.TinyInt).Value = item.Category;
            cmd.Parameters.Add("@quantity", SqlDbType.Int).Value = item.Quantity;
            cmd.Parameters.Add("@damage", SqlDbType.NVarChar, 50).Value = item.Damage == null ? DBNull.Value : trim(item.Damage, 50);
            cmd.Parameters.Add("@properties", SqlDbType.NVarChar, 255).Value = item.Properties == null ? DBNull.Value : trim(item.Properties, 255);
            cmd.Parameters.Add("@ac", SqlDbType.Int).Value = (object?)item.ArmorClass ?? DBNull.Value;
            cmd.ExecuteNonQuery();
        }

        private static string? str(JsonElement e, string field) =>
            e.ValueKind == JsonValueKind.Object && e.TryGetProperty(field, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : null;

        private static string? firstString(JsonElement e, string field) =>
            e.ValueKind == JsonValueKind.Object && e.TryGetProperty(field, out var v) && v.ValueKind == JsonValueKind.Array
                ? v.EnumerateArray().Where(x => x.ValueKind == JsonValueKind.String).Select(x => x.GetString()).FirstOrDefault(x => !string.IsNullOrEmpty(x))
                : null;

        private static string trim(string s, int max) => s.Length > max ? s[..max] : s;

        private static string titleCase(string key) =>
            string.Join(' ', key.Split('-', StringSplitOptions.RemoveEmptyEntries).Select(w => char.ToUpperInvariant(w[0]) + w[1..]));
    }
}
