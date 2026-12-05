namespace DndServer.Campaign.Models
{
    public class CampaignPlayerModel
    {
        private int _id;
        private string _username;
        private string _firstName;
        private string _charachterName;
        private long _updateTime;

        public int Id { get => _id; set => _id = value; }
        public string Username { get => _username; set => _username = value; }
        public string FirstName { get => _firstName; set => _firstName = value; }
        public string CharachterName { get => _charachterName; set => _charachterName = value; }
        public long UpdateTime { get => _updateTime; set => _updateTime = value; }

        // Party summary from the character's sheet (defaults when HasSheet is false)
        public bool HasSheet { get; set; }
        public string ClassName { get; set; } = "";
        public int Level { get; set; }
        public int CurrentHp { get; set; }
        public int MaxHp { get; set; }
        public int TempHp { get; set; }
        public int ArmorClass { get; set; }
        public List<string> Conditions { get; set; } = new List<string>();
        /// <summary>The GM has awarded a level that the player hasn't taken yet ("Levelling up").</summary>
        public bool LevelUpPending { get; set; }
    }
}
