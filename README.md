# Just a Backpack

Just a Backpack adds a craftable backpack with **27 storage slots** to Minecraft. Wear it on your back while exploring, or set it down at camp and open it like a container.

## Features

- **Quick access.** Right-click the air while holding the backpack, or press **B** to open it. You can change the key in Minecraft’s controls.
- **Placeable storage.** Sneak and right-click a block to place the backpack. Right-click the placed backpack to open it.
- **Three built-in styles.** Choose Standard, JO-39, or Strawberry in the customization menu. The 3D preview rotates on its own and can be dragged to inspect the model.
- **Custom models.** Put cuboid-based Blockbench `.bbmodel` files with embedded PNG textures in `config/Backpacks` and restart the game. The file name appears in the style picker.
- **Multiplayer models.** Server owners can add styles through the server’s `config/Backpacks` folder. When the server allows player uploads, other players can see a player’s custom backpack, while only its owner can select that style.
- **Lighting.** The placed Standard backpack emits level 6 block light. With the optional LambDynamicLights mod, it also emits dynamic light when held or worn.

## Supported versions

| Minecraft | Loader | Required mods |
| --- | --- | --- |
| 1.21.1 | NeoForge | Curios API |
| 26.3 | NeoForge | Curios API |
| 26.3 | Fabric | Fabric API, Trinkets Updated |

Install the JAR that matches your Minecraft version and loader, along with the required mods, in your `mods` folder.

## Crafting

Build this pattern on a crafting table:

```text
L S L
L C L
L I L
```

**L** = Leather, **S** = String, **C** = Chest, **I** = Iron Ingot.

To change the recipe, edit `config/justabackpack-recipe.json` in your game or server instance.

## Credits

- **Developer** — NEOCODDER
- **Artist** — Kim_931
- **Model Artist** — By_Holodilnik
