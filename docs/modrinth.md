Think of a badge as a tiny item frame on your bundle or shulker box. Put a pickaxe on the one with your mining supplies and you can spot it at a glance. You can take the pickaxe back, too.

![Chest inventory showing item badges on vanilla bundles, Metal Bundles, and shulker boxes, with the selected tipped arrow's effects visible in the bundle preview.](https://cdn.modrinth.com/data/cached_images/d89aa1b0837e0f957b7d1f1865f24d7e52b12f14.png)

<p align="center">
  <a href="https://github.com/miniyu157/bundle-badges/commits/main"><img alt="GitHub last commit" src="https://img.shields.io/github/last-commit/miniyu157/bundle-badges?style=flat-square&logo=github"></a>
  <a href="https://github.com/miniyu157/bundle-badges/blob/main/LICENSE"><img alt="MIT License" src="https://img.shields.io/github/license/miniyu157/bundle-badges?style=flat-square&color=ff69b4"></a>
</p>

## ₊˚⊹ Features

- **Item Badges** (`Left Alt + Right-click`): Attach retrievable item badges to bundles and shulker boxes to tell them apart at a glance.
- **Bundle Sorting** (`R`): Hover over or carry a bundle in an inventory screen to reorder its contents in Creative inventory order.
- **Gather & Deposit** (`G` / `Shift + G`): In an inventory screen, hover over a bundle to gather matching items from the container it's in, or carry it to gather from the container or another bundle under your cursor. `Shift + G` deposits items back.
- **Enhanced Tooltips**: Show enchantments, potion effects, fireworks, music discs, maps, and more for the selected item in a bundle preview.
- **Weight Hints**: Highlight high-weight items in amber or red and show the selected stack's weight per item and capacity share.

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
- **Multiplayer:** Badges, sorting, and transfers require the mod on both the client and the server. Bundle tooltips and weight hints work with just the client mod.

## ❖ Mod compatibility

Install **Mod Menu** if you want an in-game settings screen.

**Extended container support**

- **Easy Shulker Boxes**: Sorting, gathering, depositing, and enhanced tooltips also work on shulker boxes and ender chests (weight hints stay bundle-only).
- **Metal Bundles**: All features are supported. Weight hints use each bundle's actual capacity.

**Works alongside**

- **Inventory Profiles Next**: Transfers skip locked slots. Shares the default `R` sort key without conflict, so sorting a bundle won't sort your inventory.
- **Traveler's Backpack**: Gather from and deposit into backpack storage (skipping unsortable slots).
- **Artifacts**: Enhanced tooltips also show ability descriptions for artifacts.

> **Retrieve your badges before uninstalling** or you may lose the items you used as badges. (｡•̀ᴗ-)✧

## ✦ FAQ

- **Can I include this in my modpack?**  
  Yes! No need to ask or credit separately—just keep the MIT License intact.
- **Will you support more Minecraft versions (or Forge / NeoForge)?**  
  It's just me working on this, so I'm focusing on Fabric 26.2–26.4 for now. If there's enough demand for another version or loader, I might look into it.
- **Why can't I use a shulker box or a filled bundle as a badge?**  
  Only empty items that are allowed inside another container can be used as badges (so an empty bundle works, while shulker boxes and non-empty containers don't).
- **The Modrinth disclosure mentions AI—how is the quality?**  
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
