# Postman collection

`DndServer.postman_collection.json` has a request for every API endpoint, in a folder per controller (Authentication, Campaign, Player, Inventory, Journal, Prep, Session with its Encounter sub-folder, GM tools, Rules, and Legacy for the old endpoints nothing calls any more).

## Using it

1. Import the collection and one environment: `DndServerLocal` (API on your machine) or `DndServerProduction`. For UAT, duplicate the production environment and point `base_Url` at the UAT server.
2. Set `user` and `password` in the environment, then run **Authentication → Login**. It stores `bearerToken` and `userId`; every other request sends the token.
3. Requests that create something store its id for the next ones: CreateCampaign → `campaignId`, CreatePlayer and CreateCharacterFromBuild → `characterId`, CreateInventoryItem → `itemId`, SaveNpc → `npcId`, SaveMonster → `monsterId`, and so on. Set the others (`sessionId`, `combatantId`, ...) by hand from a response, for example GetLiveSession.
4. Bodies list every field of the request model. Requests added in Dec 2026 have placeholder values (`0`, `""`) and a description of the fields that need explaining; fill them in before sending. Live session HP changes are deltas (`-5`, `+3`), not totals.
5. Rules requests use `rulesVersion` (`srd-5.2.1`), `kind` (`monster`, `spell`, ...) and `key` (`goblin-warrior`).

## Keeping it complete

A PR that adds or changes an endpoint adds or changes its request here too. To check nothing is missing, compare the collection with the `[Http...]` routes in `DndServer/Controllers/`.

The API's real behaviour, including who may call what, is tested by `tests/e2e/`, not by this collection.
