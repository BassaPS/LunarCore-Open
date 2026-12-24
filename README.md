![LunarCore](https://socialify.git.ci/BassaPS/LunarCore-Open/image?description=1&descriptionEditable=A%20game%20server%20reimplementation%20for%20version%204.8.51%20of%20a%20certain%20turn-based%20anime%20game%20for%20educational%20purposes.%20&font=Inter&forks=1&issues=1&language=1&name=1&owner=1&pulls=1&stargazers=1&theme=Light)
<div align="center"><img alt="GitHub release (latest by date)" src="https://img.shields.io/github/v/release/BassaPS/LunarCore-Open?logo=java&style=for-the-badge"> <img alt="GitHub" src="https://img.shields.io/github/license/BassaPS/LunarCore-Open?style=for-the-badge"> <img alt="GitHub last commit" src="https://img.shields.io/github/last-commit/BassaPS/LunarCore-Open?style=for-the-badge"></div>

[EN](README.md) | [ID](docs/README_id-ID.md) | [简中](docs/README_zh-CN.md) | [繁中](docs/README_zh-TW.md) | [JP](docs/README_ja-JP.md) | [RU](docs/README_ru-RU.md) | [FR](docs/README_fr-FR.md) | [KR](docs/README_ko-KR.md) | [VI](docs/README_vi-VI.md)

Modified fork of [Melledy/LunarCore](https://github.com/Melledy/LunarCore) updated for version **4.8.51** (`v114`), licensed under **GNU AGPL-3.0** (see [`LICENSE`](LICENSE)).  
This repository publishes the complete corresponding source code of the BassaPS server (`https://bassaps.com`).

### Notable features
- Basic game features: Logging in, team setup, inventory, basic scene/entity management
- Monster battles working
- Natural world monster/prop/NPC spawns
- Character techniques
- Crafting/Consumables working
- NPC shops handled
- Gacha system
- Mail system
- Friend system (Assists are not working yet)
- Forgotten Hall (Memory of Chaos)
- Pure Fiction
- Apocalyptic Shadow
- Anomaly Arbitration (Challenge Peak) & Star Shatter (Challenge Tierce)
- ChallengeHoriz endgame mode (node graph, branching prerequisites, squad/path switching, rollback, star rewards)
- Simulated Universe / Divergent Universe / Gold & Gears / Unknowable Domain
- Currency Wars (GridFight) & Conventional Memoir events (`/memoir`)
- Permanent gacha banner management (`/gacha`)
- Automatic per-version hotfix fetching & CDN proxy
- SRTools build sync (`srTools` in `config.json`, `/password`)
- Custom combat sandbox (`/sim`, Infinite HP), Enemy Real-Stats Monitor (`F11`), and 5-tab Combat Analytics & Command Tablet (`F12`)
- Client XLua studio & camera toolkit (`/freecam`, `/fov`, `/fps`, `/speed`, `/mood`, `/weather`, `/pose`, `/clone`, `/shader`, `/noclip`, `/hideui`, `/wm`)
- Low-memory mode for 2 GB servers (streaming Excel loader, lazy bounded LRU `FloorInfo` cache, compact Netty/Jetty/Mongo pools)

# Running the server and client

### Prerequisites
* [Java 21 JDK](https://www.oracle.com/java/technologies/javase/jdk21-archive-downloads.html)

### Recommended
* [Java 25 JDK](https://www.oracle.com/java/technologies/javase/jdk25-archive-downloads.html)
* [MongoDB 4.0+](https://www.mongodb.com/try/download/community)

### Compiling the server
1. Open your system terminal, and compile the server with `./gradlew jar` (uses the checked-in 4.8.51 proto sources by default; set `GENERATE_PROTO=true` only when regenerating protos)
2. Create a folder named `resources` in your server directory
3. Download the `Config`, `TextMap`, and `ExcelBin` folders from [https://github.com/Dimbreath/StarRailData](https://gitlab.com/Dimbreath/turnbasedgamedata) and place them into your resources folder.
4. Run the server with `java -jar LunarCore.jar` from your system terminal. Lunar Core comes with a built-in internal MongoDB server for its database, so no Mongodb installation is required. However, it is highly recommended to install Mongodb anyway.

### Connecting with the client (Fiddler method)
1. **Log in with the client to an official server and Hoyoverse account at least once to download game data.**
2. Install and have [Fiddler Classic](https://www.telerik.com/fiddler) running.
3. Copy and paste the following code into the Fiddlerscript tab of Fiddler Classic. Remember to save the fiddler script after you copy and paste it:

```
import System;
import System.Windows.Forms;
import Fiddler;
import System.Text.RegularExpressions;

class Handlers
{
    static function OnBeforeRequest(oS: Session) {
        if (oS.host.EndsWith(".starrails.com") || oS.host.EndsWith(".hoyoverse.com") || oS.host.EndsWith(".mihoyo.com") || oS.host.EndsWith(".bhsr.com")) {
            oS.oRequest.headers.UriScheme = "http";
            oS.host = "localhost"; // This can also be replaced with another IP address.
        }
    }
};
```

4. If `autoCreateAccount` is set to true in the config, then you can skip this step. Otherwise, type `/account create [account name]` in the server console to create an account.
5. Login with your account name, the password field is ignored by the server and can be set to anything.

### Server commands
Server commands can be run in the server console or in-game. There is a dummy user named "Server" in every player's friends list that you can message to use in-game commands.

```
/account {create | delete} [username] (reserved player uid). Creates or deletes an account.
/avatar {cur | all | lineup} lv(level) p(ascension) e(eidolon) s(skill levels). Sets the current avatar's properties
/buildavatar [{avatar id} | cur | all | lineup]. Creates a set of relics for the selected avatars
/clear {relics | lightcones | materials | items} lv(filter level). Removes filter items from the targeted player's inventory.
/energy. Refills all characters energy in current lineup.
/gender {male | female}. Sets the player gender.
/give [item id] x(amount) lv(level) r(rank) p(promotion). Gives the targeted player an item.
/giveall {materials | avatars | lightcones | relics | usables} lv(level). Gives the targeted player items.
/heal. Heals your avatars.
/help. Displays a list of available commands.
/kick @[player id]. Kicks a player from the server.
/lineup [avatar ids]. USE AT YOUR OWN RISK. Sets your current lineup with the specified avatar ids.
/mail [content]. Sends the targeted player a system mail.
/permission {add | remove | clear} [permission]. Gives/removes a permission from the targeted player.
/refill - refill your skill points in open world.
/reload. Reloads the server config.
/scene [scene id] [floor id]. Teleports the player to the specified scene.
/setlevel [level] - Sets the targeted player's trailblazer level.
/spawn [npc monster id/prop id] s[stage id] x[amount] lv[level] r[radius] <battle monster ids...>. Spawns a monster or prop near the targeted player.
/status. Displays the status of the server.
/stop - Stops the server
/tp [x] [y] [z]. Teleports the player to the specified coordinates.
/unstuck @[player id]. Unstucks an offline player if theyre in a scene that doesnt load.
/worldlevel [world level]. Sets the targeted player's equilibrium level.
```
