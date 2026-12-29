Think of a badge as a tiny item frame on your bundle or shulker box. Put a pickaxe on the one with your mining supplies and you can spot it at a glance. You can take the pickaxe back, too.

![Chest inventory showing item badges on vanilla bundles, Metal Bundles, and shulker boxes, with the selected tipped arrow's effects visible in the bundle preview.](https://cdn.modrinth.com/data/cached_images/d89aa1b0837e0f957b7d1f1865f24d7e52b12f14.png)

<p align="center">
  <a href="https://github.com/miniyu157/bundle-badges/commits/main"><img alt="GitHub last commit" src="https://img.shields.io/github/last-commit/miniyu157/bundle-badges?style=flat-square&logo=github"></a>
  <a href="https://github.com/miniyu157/bundle-badges/blob/main/LICENSE"><img alt="MIT License" src="https://img.shields.io/github/license/miniyu157/bundle-badges?style=flat-square&color=ff69b4"></a>
</p>

## ₊˚⊹ Features

- **Item Badges** (`Left Alt + Right-click`): Attach retrievable item badges to bundles and shulker boxes to tell them apart at a glance.
- **Quick Sort** (`R`): Hover over or carry a bundle to reorder its contents in Creative inventory order.
- **Gather & Deposit** (`G` / `Shift + G`): Gather matching items from a container into your bundle, or deposit them back. You can also carry a bundle over another one to transfer directly. if nothing there matches, press `Shift + G` again to dump everything in.
- **Better Hover Previews** *(client-only)*: See enchantments, potion effects, fireworks, music discs, maps, and more for the selected item in a bundle preview, not just a name like "Enchanted Book" or "Music Disc".
- **Weight Hints** *(client-only)*: An egg or ender pearl takes up as much bundle space as four regular items, and a single tool fills a vanilla bundle alone. Items like these are highlighted in amber or red, and selecting one shows exactly how much space it takes.

All features are on by default and can be toggled or rebound in **Mod Menu** (or the vanilla Key Binds screen).

> See the [Chinese README](https://github.com/miniyu157/bundle-badges/blob/main/README.md) for details on badge restrictions, transfer rules, and locked slots. 𐔌՞. .՞𐦯

## ୨ৎ Installation

Bundle Badges requires **Fabric Loader 0.20.1+** and **Fabric API**. Choose the file for your Minecraft version.

| Minecraft | Minimum Fabric API version |
| --- | --- |
| 26.4 | `0.169.3+26.4` |
| 26.3 | `0.166.2+26.3` |
| 26.2 | `0.161.2+26.2` |

- **Singleplayer:** Install on the client.
- **Multiplayer:** Badges, Quick Sort, and Gather & Deposit require the mod on both the client and the server. Client-only features work on any server.

## ❖ Mod compatibility

Install **Mod Menu** if you want an in-game settings screen.

**Recommended companions**

- **Bundle Upgrade**: Makes it easier to pick and move items inside bundles. Like Bundle Badges, it adds no new items or extra capacity, and the two don't overlap, so they pair well.
- **Easy Shulker Boxes**: Lets you use shulker boxes and ender chests without placing them, but sorting them or moving matching items in bulk still means putting the box down. Bundle Badges brings Quick Sort, Gather & Deposit, and Better Hover Previews to them, so you rarely need to place one at all.

**Works alongside**

- **Inventory Profiles Next**: IPN doesn't sort inside bundles, which is what Quick Sort was made for. Both use `R` by default without conflict (sorting a bundle won't sort your inventory), and Gather & Deposit skips locked slots.
- **Metal Bundles**: Every tier is supported, with gathering and weight hints based on each bundle's actual capacity.
- **Traveler's Backpack**: Gather from and deposit into backpack storage (skipping unsortable slots).
- **Artifacts**: Shows artifact ability descriptions in hover previews.

> **Retrieve your badges before uninstalling** or you may lose the items you used as badges. (｡•̀ᴗ-)✧

## ✦ FAQ

- **Can I include this in my modpack?**  
  Yes! No need to ask or credit separately, just keep the MIT License intact.
- **Will you support more Minecraft versions (or Forge / NeoForge)?**  
  It's just me working on this, so I'm focusing on Fabric 26.2–26.4 for now. If there's enough demand for another version or loader, I might look into it.
- **Why can't I use a shulker box or a filled bundle as a badge?**  
  Only empty items that are allowed inside another container can be used as badges (so an empty bundle works, while shulker boxes and non-empty containers don't).
- **The Modrinth disclosure mentions AI. How is the quality?**  
  Core mechanics, edge cases (like preventing item loss), and multiplayer sync have all been reviewed and tested in-game. That includes small details for developers:

  <details>
  <summary>Preview: how build info is formatted in Mod Menu</summary>

  ![Mod Menu build version labels and hover tooltips showing commit hashes, timestamps, and local changes.](https://raw.githubusercontent.com/miniyu157/bundle-badges/main/docs/build-info-preview-en_us.png)

  </details>

- **Will you add other languages, or can I fix/contribute translations?**  
  Yes! I write the Simplified Chinese text myself and use AI to help translate and polish the English version. If anything reads awkwardly, or you'd like to add your own language, feedback and translation PRs are always welcome.

## ｡˚ Contributing & Feedback

Bundle Badges is an open-source and actively maintained mod. Anyone is welcome to contribute code or translations. To keep things tidy, please use the right channel:

- **Bug reports:** [GitHub Issues](https://github.com/miniyu157/bundle-badges/issues)
- **Feature ideas & questions:** [GitHub Discussions](https://github.com/miniyu157/bundle-badges/discussions) *(please keep new ideas out of Issues)*
- **Code & translations:** [Pull Requests](https://github.com/miniyu157/bundle-badges/pulls)

Licensed under the [MIT License](https://github.com/miniyu157/bundle-badges/blob/main/LICENSE).
