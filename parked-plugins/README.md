# Parked plugins

Own plugins kept out of the Gradle source tree so the client compiles against current upstream.
They still use the removed `util.gameobject.Rs2GameObject` API and must be ported to
`Microbot.getRs2TileObjectCache().query()` before they can be restored.

To restore one: `git mv parked-plugins/<name> runelite-client/src/main/java/net/runelite/client/plugins/microbot/<name>`
