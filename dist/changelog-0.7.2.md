# Thaumaturgic Aromara 0.7.2

- Fixed Mercurial Edge oil deleting the off-hand item when it saves a weapon that breaks on a hit
- Fixed Mercurial Edge oil copying a tool that was put in an item frame or given to an allay
- Fixed a Servoscrivener riddle emptying the whole jar instead of taking only what it needs
- Fixed a brazier effect datapack with a bad entity tag crashing the server
- Fixed the Arcane Brazier and Pressing Stone giving back their contents when clicked with a refused item
- Fixed blocks and items not working normally when used on the Arcane Brazier or Pressing Stone
- Fixed Harming brews on a brazier healing undead mobs
- Fixed rancid oil phials showing the effect of the scent they spoiled from
- Fixed the Scent Phial recipe using up a phial that still holds essentia
- Fixed the Brazier Cart losing its contents when broken in creative mode
- Fixed portal ritual offerings merging with the same items dropped by someone else
- Fixed a Pressing Stone broken while working letting the same bundle give all its crystals again
- Fixed clicking a Servoscrivener that holds a brief also using the item in the off hand
- Fixed a Servoscrivener showing the wrong riddle or none after a datapack changes it partway through
- Fixed a dying portal still taking ritual offerings
- Fixed portal rituals that list the same offering more than once only asking for one
- Fixed brazier brews with a burn time under 4 seconds having no effect
- Fixed a dropped stack not looking smaller after a Candle Vat or ritual portal takes from it
- Fixed losing a Brazier Cart, crystal or finished brief when another mod stops it from appearing
- Added a water bucket putting out a lit Arcane Brazier or Brazier Cart, as in the original mod
- Added a redstone signal pausing the Candle Vat, as in the original mod
- Added a config file with switches for the Brazier Cart, brazier brews, huge vishrooms and JEI support
- Added a block tag for the crucibles a Heating Element works on
- Changed bundle, Arcane Brazier, Pressing Stone and Heating Element crystal costs to match the original mod
- Changed the Servoscrivener research to ask for 3 eldritch observations, as in the original mod
- Changed the background of the Aromara research tab
- Improved performance of working Candle Vats and lit braziers

## 0.7.1

- Fixed the Pressing Stone, Arcane Brazier, Candle Vat and Servoscrivener being invisible on 1.21.1
- Fixed automation pulling fuel back out of the Brazier Cart
- Fixed JEI showing the wrong brazier fuels when a pack changes the fuel tag
- Fixed oils that target a custom gear tag not crafting onto that gear
- Fixed tool-saving oils ignoring their set chance and food cost
- Fixed portal rituals from different packs sharing research and offerings
- Fixed old portals with unclear saved offerings, which now give the items back
- Added a way to replace a lost research brief by using parchment on the Servoscrivener
- Added both Ethereal Bloom effects to the Burning Scents and Imbuing Scents research pages
- Changed the network version so mismatched clients and servers get a clear message at login
