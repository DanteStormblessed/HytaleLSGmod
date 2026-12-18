# Changelog

## 1.0.0 — First public release

- LifeSync Statue: craftable block (Workbench, Tinkering) that opens the LifeSync-Games panel.
- Two ways to sign in: link with the LSG Client desktop app, or log in with a LifeSync-Games account.
- Automatic link: if LSG Client is open and signed in, the player is linked on join (no second login at the Statue).
  `/lsg logout` turns it off until the player rejoins; `AutoLinkLsgClient: false` disables it.
- Reward catalog with 8 rewards, each paid with points from one dimension (Social, Physical, Affective, Mental):
  3 Super Regeneration potions (Health, Mana, Stamina), Blessed Blueberries and the 4-piece Oathsworn Armor set.
- Rewards can also be redeemed from the LSG Client overlay (F3); the mod delivers them in-game.
- Player profile with point balances per dimension and redemption history.
- Connects to the official LifeSync-Games servers (`https://core.lifesyncgames.info`) by default.
- Built for Hytale release 0.8.1.
