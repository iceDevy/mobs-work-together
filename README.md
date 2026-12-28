# Mobs Work Together

Minecraft mod where mobs hunt you as a team. Zombies climb on each other to reach you, spiders carry creepers over your wall, and they can all hear you.

It's game AI, not an LLM. It runs in your world and doesn't need the internet.

[Download on CurseForge](https://www.curseforge.com/minecraft/mc-mods/mobs-work-together)

## Build

You need Java 25.

```
./gradlew build
```

The jar ends up in `build/libs`. This builds the Minecraft 26.3 version. The same source is used for 1.20.1 to 26.4, the `//#if MC` lines are for those. The script that converts them isn't in here yet.

## Bugs

Open an issue with your Minecraft version, mod loader and log.

## License

All rights reserved. You can read the code, but please don't reupload it or use it in your own mod without asking.
