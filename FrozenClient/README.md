# Frozen Client (Fabric, Minecraft 1.21.11)
Winter PvP HUD: keystrokes, CPS, FPS, ping, armor durability, potion timers, snowy title screen. Display only, no hacks.
Keys: Right Shift = toggle HUD. Snow toggle is bindable in Controls > Frozen Client.

## Get the .jar (no coding)
1. Make a free GitHub account, create a new repo, upload all these files (keep the .github folder).
2. Open the Actions tab > Build > wait ~2 min > download "FrozenClient-jar".
3. Put the jar in .minecraft/mods next to Fabric API and launch with the Fabric 1.21.11 profile.

## Or build locally
Install JDK 21 + Gradle 8.12, run `gradle build`, jar is in build/libs.

## More FPS
The mod applies an FPS preset on first launch (rebind/reapply in Controls > Frozen Client > Apply FPS Preset).
For the biggest boost also install these from Modrinth (Fabric 1.21.11): Sodium, Lithium, FerriteCore, Entity Culling, ImmediatelyFast.

## v1.1 additions
- Edit HUD Layout (default key: Right Ctrl): drag panels, click one then Smaller/Bigger, Reset, Done. Layout is saved in config/frozenclient.properties.
- Winter title-screen panorama (snowy pines, aurora, stars) bundled as textures.
- Winter sun, moon and clouds textures.
- Light snow overlay in game (Toggle Title Snow key turns snow off everywhere).

## v1.2 additions
- Icy hotbar and selection frame textures.
- Icy blue enchantment glint for enchanted items.
- Shimmer and sparkle overlay on gear (tools, weapons, armor) in the hotbar.
