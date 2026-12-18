# Inventory aspect tooltips for DJDMM v0.42.1

Baseline: `c3bced9b93f4d475082b509cc8131e045a3bfe5b` (Forge 47.4.10 / Minecraft 1.20.1 / Java 17).
The official Thaumcraft 6.1.BETA26 binary uses a Shift (default) tooltip hook in container screens.
Its code predates the modern Forge tooltip pipeline: ItemTooltipEvent inserts whitespace and
RenderTooltipEvent.PostBackground draws icon and number overlays. Verified against the original
BETA26 JAR SHA-256 `9425f8643581b27ff8845b087c8bc6fc10425a32942f1a3f0e265ce6b38f7b5f`,
with the reconstructed source at `954022bb777b7546281fb36df8522f0ba6b43f81` used for readability.
The port implements server-side aspect resolution and the separate thaumometer HUD, not the
inventory callback. It likely retained neither the old callback nor a modern adapter; the
maintainer's reason is not known. This patch is a separate implementation using the Forge API.

## Use

Hold Shift while hovering an item in an inventory or chest. No thaumometer, scan,
or research is required. Values are per item, not per stack. With the optional
sync channel, a patched server supplies its aspect rules on join and datapack
reload. An unpatched server continues working with the mod's bundled aspect
rules and the server's ordinary synced crafting recipes and tags.

## Build and verification

```bash
bash validation/shift-tooltip/check.sh
bash gradlew --no-daemon build
bash gradlew --no-daemon runGameTestServer -PshiftTooltipTests -x downloadAssets
```

With a fresh profile, check Shift visibility over unscanned coal and a torch, then
release Shift while still hovering. Check that one item and a stack of 64 show the
same counts, regular tooltips and bundle previews remain intact, and that narrow
tooltips near screen edges wrap icons. Repeat on a chest, with empty hands.
For multiplayer, try a matched pair and a stock server, then retest with an aspect
datapack override and after switching between worlds.
