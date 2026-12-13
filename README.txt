BANG MOD (Forge 1.20.1)
=======================

HOW TO BUILD (Windows)
1. Install Java 17 (JDK): https://adoptium.net -> Temurin 17 (LTS), Windows .msi.
   During install, turn ON "Set JAVA_HOME variable".
2. Unzip this folder somewhere simple, like your Desktop.
3. Open the folder, click the address bar at the top, type  cmd  and press Enter.
4. In the black window, type:   gradlew build   and press Enter.
   The first build downloads Minecraft + Forge, so it can take 5-15 minutes.
5. When it says BUILD SUCCESSFUL, your mod is at:  build\libs\bangmod-1.0.0.jar

HOW TO INSTALL (Modrinth app)
- Open your Forge 1.20.1 profile, go to Content, and add bangmod-1.0.0.jar
  (or open the profile folder and drop the .jar into the "mods" folder).

HOW TO USE
- Hold B: your hand rises into a finger gun and the screen edges darken.
- Look at a mob (ideally with a wall behind it) and release B: BANG.
  * The mob is cut in two across the body: the upper half is knocked
    away along your shot, the lower half leans. The torso between them is
    simply gone (see-through). Blood splashes fly toward the wall. Then the
    rest is slowly consumed over 10 seconds.
  * The force carries on into the wall behind it and blows an oval
    crater, with a shattered rim, cracks and ink streaks around it.
  * Shooting a wall directly makes the same crater.

CRATER SETTINGS (config/bangmod-common.toml, created on first run)
- redBlood: true = dark blood red splashes (default), false = black ink.
  (needs a game restart)
- terrainDestruction: false = cracks and ink only, no blocks removed.
- craterRadius, craterDepth, maxBlocks, maxBlockHardness,
  blockDropChance (default 0 = no drops), respectMobGriefingRule.
- Bedrock, containers/chests/signs (anything with a block entity),
  fluids, protected (claimed/spawn-protected) blocks are never touched.

SOUND
- The Bang sound is src/main/resources/assets/bangmod/sounds/bang.ogg
  (registered in assets/bangmod/sounds.json). Replace that file with
  another short mono .ogg to change it.
- It is a clip from Chainsaw Man: fine for personal use, but don't
  publish the mod with it.

TWEAKING
- Range, damage, cooldown, slam force, sound volumes and DOOM_TICKS (how long mobs take
  to dissolve; 0 = instant kill like before) are at the top of:
  src\main\java\com\bangmod\BangAbility.java
  Change a number, save, and run  gradlew build  again.

TESTING WITHOUT MODRINTH
- gradlew runClient   opens a test copy of Minecraft with the mod loaded.
