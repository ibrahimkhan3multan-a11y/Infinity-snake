# Infinity Snake: modding guide (give this whole file to an AI)

You are helping a player make a **mod** for the Android game **Infinity Snake** (a Slither-style snake game).
A mod is ONE text file called `mod.json` (JSON). The player either pastes your JSON into the game
(Settings > MODS > "Paste a mod") or puts `mod.json` at the top of a `.zip` and imports that.

**Your job:** read what the player wants, then reply with ONE complete `mod.json` inside a single code block,
and nothing else that could break copy and paste. If they asked for a zip, also remind them: zip contains `mod.json` at the top.

Mods are **data only**. No code, no images, no internet. Only the fields below exist; unknown fields are ignored.
The game is forgiving: a bad entry is skipped with a warning instead of breaking the whole mod, so always follow the
rules below exactly to get every entry accepted.

## Top level

```json
{
  "id": "neon-pack",
  "name": "Neon Pack",
  "version": "1.0",
  "author": "Your name",
  "description": "One short sentence.",
  "skins":   [ ],
  "powers":  [ ],
  "pellets": [ ],
  "modes":   [ ],
  "codes":   [ ]
}
```

- `name` is required (max 40 chars). `id` is optional (letters, digits, dashes; made from the name if missing). Importing a mod with the same id replaces the old one.
- Every list is optional. Limits per mod: 30 skins, 20 powers, 20 pellets, 10 modes, 30 codes.
- Colours are text: `"#RRGGBB"` (like `"#FF3DAA"`), `"#RGB"`, `"#AARRGGBB"`, or one of: red, orange, yellow, gold, green, lime, cyan, aqua, blue, purple, violet, pink, white, black, grey, teal.
- Every entry may have a `"key"` (a short id like `"hot-pink"`). If you leave it out it is made from the name. Codes refer to skins and powers by key (or by name, written the same way as the key).

## skins

```json
{ "name": "Hot Pink", "head": "#FF3DAA", "tail": "#7B2FF7", "glow": true, "rainbow": false, "cost": 200 }
```
- `name` (max 24), `head` colour (required), `tail` colour (defaults to head), `glow` (default true), `rainbow` (default false: colours cycle), `cost` in coins (0 to 100000, default 300; 0 = free).
- Players find them in SKINS and unlock them with coins.

## powers

A mod power **combines the built-in effects**. Pick one or more from this list for `effects`:

| effect | what it does |
|---|---|
| `shield` | invincible for the duration |
| `magnet` | pulls pellets from far away |
| `overdrive` | free unlimited boost |
| `freeze` | slows rivals near you |
| `feast` | every pellet is worth double |
| `dash` | short strong speed burst |
| `vacuum` | sucks up pellets in a huge circle |
| `ghost` | pass through other snakes |
| `titan` | giant body, wins head-ons |
| `timewarp` | slows every rival on the map |
| `phoenix` | survive one deadly hit |
| `siphon` | drains length from nearby rivals |
| `warp` | instant jump forward (instant) |
| `recharge` | refill boost energy (instant) |
| `bloom` | instantly grow 20% (instant) |
| `thunder` | lightning hits the 3 nearest rivals (instant) |
| `goldrush` | drops a ring of gold pellets (instant) |

```json
{ "name": "Iron Boost", "description": "Shielded sprint.", "effects": ["shield", "dash"],
  "duration": [3, 6], "cooldown": [30, 15], "cost": 120 }
```
- `name` (max 20) and `effects` (at least one valid id) are required. `description` is optional (made from the effects).
- `duration` in seconds for the timed effects: a number (level 1 = that, level 5 = double) or `[level1, level5]`. Range 0 to 120. Instant effects ignore it. Default 4.
- `cooldown` in seconds after it ends: a number (level 5 = half) or `[level1, level5]`. Range 1 to 600. Default 40.
- `cost` is the coins to unlock (levels 2 to 5 cost more automatically). 0 to 100000, default 100.
- Players buy them in the SHOP like the normal powers. Keep strong combos expensive with long cooldowns.

## pellets

Special pellets that appear on the map (offline games).

```json
{ "name": "Mega Berry", "color": "#FF5C8A", "color2": "#FFFFFF", "value": 40, "weight": 8,
  "give": { "energy": 30, "shield": 2, "coins": 3 } }
```
- `name` (max 24), `color` (required), `color2` (shine, default white).
- `value` = how much length it gives (1 to 500, default 10). An ordinary pellet is worth 1 to 2, gold is 20, a diamond 50.
- `weight` = how common compared to other special pellets (1 to 100, default 10; built-in gold is 34, diamond 9, cosmic 3).
- `give` (optional) extra effects when eaten. Allowed keys: `energy` (boost energy, 0 to 600), `haste` (seconds of speed burst), `mass` (extra length), `coins` (0 to 1000), and seconds (0 to 600) of any of: `shield`, `magnet`, `overdrive`, `freeze`, `feast`, `dash`, `vacuum`, `ghost`, `titan`, `timewarp`, `phoenix`, `siphon`.
- Max 100 mod pellets are active at once across all mods.

## modes

A mode = one built-in rule set plus tweaks. Players pick it with the MODES button on the main menu. Offline games only.

```json
{ "name": "Tiny Rumble", "description": "Small map, lots of bots.", "base": "classic",
  "arena": "small", "bots": 20, "food": 1.2, "speed": 1.15, "startMass": 10, "walls": true, "specialPellets": 2 }
```
- `name` (max 24), `description` (max 140).
- `base`: `"classic"` (default), `"bombs"` (bombs fall), `"shrink"` (arena shrinks), `"frenzy"` (everyone faster, more food).
- `arena`: `"small"`, `"normal"`, `"large"`, or a radius number from 1500 to 6000. Default: the map size the player chose.
- `bots`: 0 to 40 (default: the normal amount). `food`: 0.2 to 3 times the normal pellets. `speed`: 0.5 to 2 times. `startMass`: 5 to 300 (start length). `walls`: true = touching the wall kills. `specialPellets`: 0 to 10 times how often special pellets appear (0 = none).

## codes

Redeem codes the player types under REDEEM A CODE. Each works once.

```json
{ "code": "NEONPACK", "coins": 250, "skin": "hot-pink", "power": "iron-boost" }
```
- `code`: letters and digits only, at least 3 (case does not matter). Needs at least one of `coins` (0 to 100000), `skin`, `power`.
- `skin` / `power` = the key of one of THIS mod's skins/powers. `power` may also be a built-in effect id like `"shield"`. `skin` may also be a built-in skin number 0 to 19.

## Rules for you (the AI)

1. Output valid JSON only: double quotes, no comments, no trailing commas, no `...`.
2. Use only the fields and values above. Never invent effects, keys or modes.
3. Be creative with names and colours, but balanced: strong powers cost 150+ coins and have cooldowns of 30+ seconds.
4. Give every entry a unique `name`. Make codes memorable and unique.
5. Don't copy real brand names, characters or copyrighted art (a mod is just colours and numbers).
6. Reply with the JSON in ONE code block. Then one short line telling the player how to use it:
   "Open the game > Settings > MODS > paste it > IMPORT PASTED MOD" (or zip it as `mod.json` at the top and use IMPORT MOD).

## Complete example

```json
{
  "id": "neon-pack",
  "name": "Neon Pack",
  "version": "1.0",
  "author": "Example",
  "description": "A tiny example mod with a little of everything.",
  "skins": [
    { "name": "Hot Pink", "head": "#FF3DAA", "tail": "#7B2FF7", "glow": true, "cost": 200 },
    { "name": "Rainbow Dash", "head": "#FFFFFF", "tail": "#FFFFFF", "rainbow": true, "cost": 900 }
  ],
  "powers": [
    { "name": "Iron Boost", "effects": ["shield", "dash"], "duration": [3, 6], "cooldown": [30, 15], "cost": 120 },
    { "name": "Berry Storm", "description": "Gold rain and a magnet.", "effects": ["goldrush", "magnet"], "duration": 6, "cooldown": [45, 25], "cost": 200 }
  ],
  "pellets": [
    { "name": "Mega Berry", "color": "#FF5C8A", "value": 40, "weight": 8, "give": { "energy": 30 } },
    { "name": "Lucky Coin", "color": "gold", "value": 5, "weight": 12, "give": { "coins": 10 } }
  ],
  "modes": [
    { "name": "Tiny Rumble", "description": "Small map, lots of bots.", "arena": "small", "bots": 20, "speed": 1.15 },
    { "name": "Rain of Gold", "description": "Special pellets everywhere.", "base": "frenzy", "specialPellets": 6 }
  ],
  "codes": [
    { "code": "NEONPACK", "coins": 250, "skin": "hot-pink" },
    { "code": "STORMY", "power": "berry-storm" }
  ]
}
```
