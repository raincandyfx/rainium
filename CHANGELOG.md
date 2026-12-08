# Changelog

## 1.2.0

Rainium now shares cosmetics on any server, not just ones running it, and the lyrics got a lot of new looks. This release collects everything since 1.1.0 (the 1.1.1 to 1.1.10 dev builds).

### Cosmetics on every server
- **Players with Rainium see each other's cosmetics on any server**, through the Rainium relay, the way Online Emotes works for Emotecraft. If the server runs Rainium itself, the relay steps aside and the server handles it.
- **The relay runs on Cloudflare**, so nobody has to host anything. Players only connect to the relay, never to each other, so nobody's IP address is shown to other players.
- **Nobody can pretend to be you.** The relay checks your account with Mojang, the same way a server does. Your login token never leaves your game. Offline accounts can't use it.
- **Only what you show on yourself is shared.** Layers you set to show on other people stay your own view. Lyrics are never shared.
- **Light on the network.** Your look goes out as a small list of settings plus your models and pictures, and every file is sent only once:
  - Changing a colour or a size sends only that list.
  - Changing one picture sends only that picture.
  - A look you've worn before sends nothing.
  - Nothing is sent while the editor is open.
  - How cosmetics move and react is worked out on each player's own computer, so nothing streams while you play.
- **See myself as others see me** (on by default): press F5 and you're drawn from the copy that went to the relay and came back, so you can check sharing works without a second player.
- **Settings > Multiplayer** has the switch for sharing, the relay address, its status, and the mirror switch.
- **Server owners:** Rainium servers need 1.2.0, because the sharing protocol changed.

### OneClient
- Your cosmetics and reactions show on you in OneClient's title-screen lobby. Friends standing with you there only get layers you set to show on others.

### Lyrics
- **Scatter has three styles:** Typed lines (Lyrics+-style lines typed out near your crosshair, shrinking as they fade), Words (the 1.1.0 look) and Video.
- **Scatter colours and fonts:** peach, white, your own colour, rainbow, a colour per line, or gradients (Sunset, Ocean, Aurora, Candy, Fire, Gold or your own) running across, down, along the line, or shimmering. Eight fonts, six of them bundled.
- **On screen:** a new placement that shows lyrics as subtitles. It has karaoke highlighting, lines that slide up, and settings for position, alignment, backdrop and shadow.
- **Unsynced lyrics** show anyway, paced over the song.
- **Fade when paused**, **In a fight** (show, dim or hide) and **Hide with F1**.
- **Keys** (unbound by default) to switch lyrics on and off and nudge timing by 0.25 s, plus `/rainium lyrics` for the same from chat, and **Look this song up again**.

### Fixes and cleanup
- Fixed a big slowdown on busy servers, where Rainium was tracking every player on the server instead of only those wearing reacting outfits.
- Removed unused code, including an early self-hosted relay and a peer-to-peer experiment.

## 1.1.10

- **Fixed a big slowdown on busy servers when sharing is on.** Since the relay started confirming accounts in 1.1.9, shared outfits actually load, including the copy of your own look (for "See myself as others see me"). Any loaded outfit with reactions made Rainium watch every player on the server each tick, hundreds of them in a hub. Now only players who wear a reacting outfit are watched, plus whoever your own layers show on.
- Outfits still downloading are no longer looked for on disk every frame.
- **Note, outer skin layer:** in 1.1.9 the outer layer of the skin (hat, jacket, sleeves) stopped showing in-game, though it still showed in OneClient's lobby. It came back in 1.1.10 without a fix aimed at it, and the cause is unknown. Nothing in Rainium touches skin parts. The only overlap is that 1.1.9 is when shared outfits (and "See myself as others see me") first loaded in-game. If it comes back, check with that switch off and with Rainium removed.

## 1.1.9

- **Your cosmetics now show on you in OneClient's title-screen lobby.** While PolyPlus draws its lobby it swaps in an invisible camera player, which Rainium took for you, so the "you" in the lobby got nothing. Rainium now counts any player with your account as you.
- **The relay can confirm Minecraft accounts again.** Mojang's session server turns away Cloudflare, where the relay runs, so every sign-in was refused. The relay now asks Mojang through the Rainium site instead. This was fixed on the relay itself, so 1.1.6 and later work without updating.
- Clearer refusal messages from the relay: it now says whether Mojang didn't recognise the sign-in or couldn't be reached.

## 1.1.8

- **OneClient's title-screen lobby** (from PolyPlus) shows your cosmetics on your player there. Rainium recognises the lobby's "you" by your account, so friends standing in your lobby no longer get your cosmetics.
- Reactions work on the lobby you too. It walks and jumps, so movement reactions fire.

## 1.1.7

- **See myself as others see me** (Settings > Multiplayer, on by default). On a server that shares cosmetics, whether it runs Rainium or goes through the relay, you're drawn from the copy of your look that came back from it. That copy was uploaded, stored and downloaded exactly as other players get it, so what you see in F5 is what they see. It's a way to check sharing works without a second player.
- Your own layers are drawn until that copy is of your current look, in singleplayer, and while an editor is open. The line under the switch says which you're seeing and why.

## 1.1.6

- **Every file is sent once.** Your look is now shared as a small list of settings plus your models and pictures, each by a fingerprint (hash). The server, the relay and other players keep what they've had, across servers and sessions.
  - Changing only settings (a colour, a size, a reaction) sends only that list.
  - Changing one picture sends only that picture.
  - A look you wore before sends nothing at all.
- **Nothing is sent while you edit.** Your look goes out once, two seconds after you close the editor, not after every change.
- **Nothing streams while you play.** How cosmetics move and react is worked out on each player's computer from what the game shows of the wearer. Lyrics are never shared.
- **The relay now runs on Cloudflare Workers**, so there's nothing to host. It's on by default (**Settings > Multiplayer > Share without the server**). Players only ever connect to the relay, never to each other, so nobody's IP address is shown to other players.
  - It keeps every file once for everyone, whichever server it was shared on.
  - It sends parts of 240 KB instead of 28 KB, and its keep-alive pings cost nothing, so it stays within Cloudflare's free limits.
- **Servers running Rainium** need this version: the protocol changed (version 3). `/rainiumserver install` still turns what a player wears into a cosmetic zip.
- Unused code was removed, including the self-hosted relay jar from 1.1.5 and a peer-to-peer experiment that was never switched on.

## 1.1.5

- **Cosmetics on servers without Rainium:** players with Rainium now see what each other show on themselves on any server, through the new **Rainium relay**, the way Online Emotes does it for Emotecraft. A few seconds after you join a server that doesn't run Rainium, Rainium joins that server's room on the relay; when the server runs Rainium itself, the relay isn't used and the server handles it.
- The relay signs you in the way a Minecraft server does, through Mojang's session server, so nobody can pretend to be you. Rooms are a hash of the server's address, not the address.
- **Settings > Multiplayer:** **Share without the server**, the **Relay** address, and its status.
- **`rainium-relay-<version>.jar`** is attached to every release for running a relay (Java 21, no dependencies; see relay/README.md).

## 1.1.4

- **On screen lyrics:** a new placement that draws the lyrics over the game like subtitles: the sung line with up to three lines around it, karaoke lighting of the sung words, lines that slide up, and height, across, align, backdrop and shadow settings. It uses Scatter's colours, gradients and fonts.
- **Unsynced lyrics:** songs that only have lyrics without times now show them, paced over the song (on by default, with a switch). The status says the timing is a guess.
- **Fade when paused**, **In a fight** (show, dim or hide) and **Hide with F1**.
- **Lyrics keys** in Controls (unbound by default): on/off, sooner and later by 0.25 s, with a note over the hotbar.
- **`/rainium lyrics`**: the song and offset, or `on`, `off`, `toggle`, `earlier`, `later`, `offset <seconds>` and `again`.
- **Look this song up again** on the lyrics page.

## 1.1.3

- **Gradient colours for Scatter:** letters blend between two colours: Sunset, Ocean, Aurora, Candy, Fire, Gold, or your own two. The gradient runs across each row, down the rows, along the whole line, or as a shimmer that sweeps back and forth. In the Words style it runs word by word through the line.
- **Fonts for Scatter:** Minecraft (the default), Unifont, and six that come with Rainium: Clean (Poppins), Serif (DM Serif Display), Mono (Space Mono), Script (Pacifico), Tall (Bebas Neue) and Retro (VT323). All are under the SIL Open Font License.

## 1.1.2

- **Scatter styles:** pick **Typed lines** (the Lyrics+-style look from 1.1.1), **Words** (Scatter as it was in 1.1.0, back again) or **Video** (the lyric panel, what Whole lines was). Your old Whole lines setting carries over.
- **Scatter options:** colour (peach, white, your custom text colour, a slow rainbow, or a soft colour per line), spread, fade time and shrink as it goes; for typed lines also type out (or show the whole line at once), shadow, keep facing me and characters per row.
- **Typed lines are closer to Lyrics+:** a little smaller, landing more freely around the crosshair, and an old line now shrinks to about half as it fades.

## 1.1.1

- **Scatter lyrics are typed lines now.** Each line appears on its own near your crosshair in Minecraft's font with a soft shadow, wrapped into short rows and typed out letter by letter in step with the singing. It stays where it appeared, faces you upright, and shrinks and fades when the next line starts, while the new one types in somewhere else. The default colour is a warm off-white; your text colour, size, opacity, float, **Through blocks**, **Keep out of walls** and **Move with me** still apply. The old word-by-word look is replaced.
- **Whole lines (video)** is unchanged: it still scatters the lyric panel, with the video.

## 1.1.0

Rainium works in multiplayer now, through a server install, and lyrics can scatter around your crosshair. This release collects everything added since 1.0.0 (the 1.0.1 to 1.0.5 dev builds).

### Multiplayer: Rainium on the server

Put Rainium on the server too and players with Rainium see each other's cosmetics. Players without it see nothing different, and servers without it work as before.

- **Fabric servers** use the same jar as players. **Paper and Spigot servers** use the new `rainium-paper` plugin, attached to every release.
- **Each player wears only what's attached to them:** the layers they show on themselves, plus cosmetics the server gives them. Layers you set to show on other people don't draw on them on these servers.
- **Two modes:** players' own cosmetics and the server's (`own`), or only the server's (`server`).
- **Server cosmetics:** Rainium zips (a folder's **Export as zip**) in the server's `cosmetics/` folder, or a look saved from what a player wears. They're given to players, to everyone, or by permission, with a display name of your choice.
- **In the editor**, cosmetics the server gives you appear under your own layers in their own red **From this server** part of the list. They're the server's, so they can't be edited there.
- **Servers can turn players' own cosmetics off** while they're on it: for everyone, for one player, or in chosen worlds (minigames, arenas...). They then don't show at all, even on the player's own screen, and the editor shows them locked with a red padlock. The server can't see, change or delete them, and they show again on other servers.
- **Rules for players' own outfits:** the largest size, the most layers, and whether particle layers are allowed. An outfit that breaks them isn't shared, and its owner is told why.
- **LuckPerms** (or any permissions plugin): `rainium.admin` manages Rainium, `rainium.upload` shares your own cosmetics, `rainium.cosmetic.<id>` wears a server cosmetic (for a rank, say). It works on Fabric through LuckPerms' permissions API, and on Paper through Bukkit permissions. Changes show within about ten seconds.
- **The Server tab (admin panel)** in the editor, for admins: the mode, players' own cosmetics on or off, sharing by default, the largest outfit, the most layers, particles, worlds with no cosmetics, a join message, send rate and upload cache, reloading; per cosmetic: everyone wears it, the name players see, give it to or take it from everyone online, remove it; per player: their world and outfit, their own cosmetics on or off, give or take each cosmetic (ones from a permission are marked), save their look as a new cosmetic; and recent admin actions.
- **Commands:** `/rainiumserver mode`, `list`, `give`, `take`, `giveall`, `takeall`, `everyone`, `rename`, `install`, `remove`, `wearing`, `lock`, `unlock`, `set`, `log`, `reload`. Every admin action is also kept in `actions.log`.
- **Light on the network:** outfits are sent once, by hash, in small parts with size limits on both sides, and kept in a cache so an unchanged look isn't sent again. Zips from other players are size-checked and only Rainium's own formats are read.
- **Privacy:** on a server that runs Rainium in `own` mode, the layers you show on yourself are sent to that server and the players there. Who else your layers show on is never sent, and nothing is sent on servers without Rainium.

### Lyrics

- **Scatter placement:** a third mode next to Fixed and Follow opponent. Each word appears on its own as it's sung, near your crosshair and facing you with a slight random tilt, then fades a second or two later. Each takes the roomiest of 28 tries in one of four columns across the view, so words don't pile up. There's no video in this mode, so it costs little. **Move with me** works in it.
- **Whole lines:** a switch in Scatter that scatters a line at a time instead, with the video: each line is the usual panel in a new spot near your crosshair, clear of the last one.
- **Keep out of walls** (on by default, all modes): a spot behind a wall is pulled in front of it and shrunk to look the same size, and one buried in the ground is lifted out. In Follow opponent mode it stays on the same line of sight to the opponent.

## 1.0.5 (dev build)

More options for server admins, in the Server tab and as commands:
- **Worlds with no cosmetics** (minigames, arenas...): nobody wears anything there, not even on their own screen. Cosmetics come back when they leave.
- **Upload rules** for players' own outfits: the most layers, and whether particle layers are allowed. An outfit that breaks them isn't shared, and its owner is told why.
- **Join message** for players with Rainium.
- **Per cosmetic:** everyone wears it (players who join later too), the name players see in their red list, and give it to or take it from everyone online (`giveall`, `takeall`, `everyone`, `rename`).
- **Per player:** the world they're in and how many layers their own outfit has.
- **Recent actions:** who changed what, shown in the panel and with `/rainiumserver log`, and kept in `actions.log`.
- Works with 1.0.4 clients and servers (the protocol is unchanged); the new panel rows need 1.0.5 on the admin's side.

## 1.0.4 (dev build)

- **Server tab (admin panel)** in the editor for server admins (`rainium.admin` or operators): the mode, players' own cosmetics on or off, sharing by default, the largest outfit, send rate and upload cache, reloading, removing installed cosmetics, and per player: their own cosmetics on or off, give or take each cosmetic (ones from a permission are marked), and save their look as a new server cosmetic.
- **Server cosmetics in their own red part of the layer list** ("From this server"), under your own layers. They can't be edited there.
- **Servers can turn players' own cosmetics off** while they're on it, for everyone (`client_cosmetics` in config.json, or the panel) or one player (`/rainiumserver lock <player>`). They then don't show at all, even on the player's own screen, and the editor shows them locked with a red padlock. The server can't see, change or delete them; they show again on other servers.
- New commands: `/rainiumserver lock|unlock <player>` and `/rainiumserver set <setting> <value>`.
- The protocol changed: 1.0.4 clients and servers (and the Paper plugin) need to match.

## 1.0.3 (dev build)

- **Multiplayer through a server install.** Put Rainium on the server too (the same jar on a Fabric server, or the new `rainium-paper` plugin on Paper and Spigot), and players with Rainium see each other's cosmetics. Servers without it are unchanged.
  - Each player wears only what's attached to them: the layers they show on themselves, plus cosmetics the server gave them. Layers set to show on other people don't draw on them on these servers.
  - The server picks the mode: `own` (players' own cosmetics and the server's) or `server` (only the server's).
  - **Server cosmetics:** Rainium zips in the server's `cosmetics/` folder, or saved from what a player wears with `/rainiumserver install`. Given with `/rainiumserver give`, or with the permission `rainium.cosmetic.<id>`.
  - **LuckPerms:** `rainium.admin`, `rainium.upload` and `rainium.cosmetic.<id>` (works on Fabric through LuckPerms' permissions API, and on Paper through Bukkit permissions). Changes show within about ten seconds.
  - Outfits are sent once, by hash, in small parts with size limits on both sides, and kept in a cache so an unchanged look isn't sent again.

## 1.0.2 (dev build)

- **Scatter by whole line:** a switch in Scatter (**Whole lines**) that scatters a line at a time instead of a word at a time. Each line is the usual panel, with the video if it's on, put in a new spot near your crosshair (the roomiest of 28 tries, clear of the last line, up to 1.5 times **Distance** away), facing you with a slight tilt.

## 1.0.1 (dev build)

- **Scatter placement for lyrics:** a third mode next to Fixed and Follow opponent. Each word of the song appears on its own, at the moment it is sung, near your crosshair and facing you with a slight random tilt, then fades a second or two later. Words go to four columns across the view (alternately a little above and below the middle), each at the best of 28 tries for the most clear space from the other words up at the same time, at a distance between **Distance** and twice that. There's no video in this mode, so it costs little. **Move with me** works in it.
- **Keep out of walls** (on by default, all modes): a lyric spot behind a wall is pulled in front of it and made smaller so it looks the same size, one buried in the ground is lifted out, and in Follow opponent mode it stays on the same line of sight to the opponent.

## 1.0.0

Rainium is out of beta. This release collects everything added since 0.9.0 (the 0.9.1 to 0.9.13 dev builds): reactions, lyrics in the world, and a much bigger lyric video.

### Reactions

A layer or a folder can react to what happens to the player wearing it. **Edit reactions** (in the layer's or folder's panel) opens a full-screen node editor: wire **events** and **states** through **logic** into **actions** on the layer. Actions fade in, hold after an event and fade out, each with its own curve (or a custom one with handles).

- **Events and states:**
  - Combat: hit, crit, hurt, healed, totem pop (yours and your opponent's), kill, death, respawn, shield block and break, swing, kill streak, assist, sweep attack, knocked back, armour broke.
  - PvP: mace smash (with how far you fell), smashed by a mace, pearl thrown, pearl teleport, opponent pearled, chorus teleport, wind charge, launched, crystal hit, anchor blast, hit by a projectile, shot a player, disabled a shield, opponent's armour broke, golden apple, killed by a player, close call, double pop.
  - World: jump, land, shoot, eat, level up, a timer, splashed, riptide, firework boost, into / out of water, changed dimension, effect gained / ended, block broken / placed, picked up, fishing catch, lightning, chat word.
  - States: health, absorption, in combat, on fire, blocking, sneaking, sprinting, moving, gliding, swimming, water, lava, ground, air, riding, holding or using an item, effects, hunger, night, rain, thunder, dimension, biome, falling, opponent's health / near / holding / blocking / looking at you, sleeping, in a cobweb, low durability, few totems left, item cooling down, shield disabled, game mode.
  - Hit and Hurt can be limited to a kind of damage (melee, projectile, explosion, mace, fall, fire, magic, other).
- **Logic, sorted by what it joins:** state gates (and, or, not, nand, nor, xor, xnor); event gates (either, both, then, without, one of; the last four with a **Tolerance**); state + event (only while, unless); and hold, toggle, on/off, starts, stops and the filters (chance, cooldown, every Nth, combo, delay).
- **Actions:** show, hide, tint, opacity, glow, rainbow, size, move, rotate, spin, shake, bob, particle bursts, and 13 more: blink, flicker, colour pulse, glow pulse, pulse, heartbeat, sway, orbit, drift, wobble, roll, shiver and glitch (sway, wobble and roll pick an axis).
- **The add menu** has a search bar and groups (PvP, Combat, Damage, Movement, Items, World...), one line per node with its description behind an **i** icon. Typing searches every node by name and description.
- **Try things without waiting for a fight:** fire an event on yourself, or pretend a state is on, and watch the live preview. 21 ready-made examples (red flash and shake when hurt, spin while sprinting, ghost fade when you sneak, heartbeat at low health, kill streak orbit, mace slam, pearl blink, a combo that grows...).
- Reactions are saved with the layer and travel in exported zips; the editor can copy them as text, paste them, and save or load `.reactions.json` files. **Export layer (zip)** shares a single layer, not only whole folders.
- **Only what's used is watched.** Each check runs only while a switched-on layer or folder has a graph that uses it; with no reactions anywhere, nothing is watched, and other players are only watched when a layer with reactions is shown on them.
- **Nocturne ascended** has new default settings and ships with its reactions (6 nodes).
- **The tutorial covers reactions and lyrics:** 15 steps, including the lyrics switch and page (looks, effects, placement) and the reactions editor, which it opens for you to walk through the canvas, the add menu, logic gates, actions, trying it out and sharing.

### Lyrics in the world

Settings > **Music and lyrics** (off until you switch it on) shows the lyrics of the song playing on your computer in front of you, in time with the music. Only you see them. They have their own page (**Open the lyrics page**) with the song and sources, the look, which effects may appear and the placement.

- **What's playing:** Windows (any player in the volume flyout), macOS (Spotify or Apple Music), Linux (any player through `playerctl`). **Listen to** can be limited to Spotify.
- **Lyrics come from** your own `.lrc` files (`config/rainium/lyrics/Artist - Title.lrc`), copies saved from earlier lookups, and **lrclib.net** if you switch on **Find lyrics online** (only title, artist, album and length are sent). Also: **Sync**, **Demo song**, **Song in chat** (only you see it), **Open lyrics folder**, **Clear saved lyrics**.
- **A plane in the world.** Each line is fixed in the world, to the left or right of where you were looking, and stays there as you walk and look around; if you turn away or walk far, the next spot is in front of you again. It is drawn behind entities, so players and mobs appear over it. There is no border by default.
- **Placement:**
  - **Fixed:** placed by the usual rules, then stays at that spot.
  - **Follow opponent:** beside the opponent you are fighting, at the same size on screen, changing side only when the line is over. It never overlaps them: the clearance is measured on the screen with the panel's real turned shape, snaps clear instead of gliding through, and goes to the other side if there is no room.
  - **Face me:** the Fixed panel keeps turning to face you, in all three dimensions (its front towards your eye, its top as upright as that allows), for a share of each line and/or a number of seconds, then stays at that angle. Follow also turns to face you in 3D.
  - **Move with me:** the panel is carried along as you walk for the same two inputs, then stays put.
- **Never in the way:** lyrics never cover the one you are fighting (or the player or monster nearest your aim) and slide aside with a buffer; "Keep on screen" and "Avoid enemies" are switches; effects can spill past the picture's edge; **Through blocks** decides whether walls hide them. They never move your view or change the world.
- **Settings:** size as a percentage (100 is the old Medium, no upper or lower limit; old Small / Medium / Large carry over), opacity, float, distance, height and sideways position as typed numbers, font, text and accent colour, speed, backdrop, halo, panel roll, gap, frame, HUD, colour fringe %, grain %, frame rate, plus per-layout and per-way on/off lists.
- **Simple look:** the sung line fills in word by word, used while the music video isn't available.

### The lyric video

The music video look is drawn by Rainium itself, in Java (no MCEF or browser needed).

- **183 layouts**, each with its original usual weight: core and kinetic layouts, typography, print and paper objects (magazine spread, ransom note, newspaper, record, cassette, postcard, tanzaku, omikuji, hanging scroll...), playful and faux-3D ones (cube, flip cards, balloons, LED scroll, crossword, kaleidoscope, dominoes...), and twelve found-footage horror layouts. Each line picks one that suits its length, leaning on the style's taste and away from what was just shown.
- **27 styles**, including Sakura, Deep Sea, Sunset Gradient, Forest Notebook, Vaporwave, Newsprint, Synth 80s, Kraft Paper, Candy, Acid, Ink and Vermilion, Gold Night, and three horror ones (Ruins, Late-Night Recording, Cursed Letter). Horror layouts, holds, effects and ways only come up in the horror styles. Plus **Japanese motifs** (a red seal, a brush circle, a vertical katakana tag), **New effects** (glitch tears) and **New variation**.
- **144 ways in and 123 ways out**: masks, slides, flips, folds, staggers, stamps, springs, light and screen effects, print and paper (peel, crumple, tear, shred), kinetic and typographic sets; exits such as dissolve, burn, vacuum, sand, balloon, rocket, lights off, candle, glass break, matrix, snake, eraser and flood. Each can be switched off.
- **52 holds**, **62 text looks** (outline, extrude, shadows, glow, neon, chrome, rainbow, halftone, marker, karaoke fill, ransom, sticker...), **66 backgrounds** (only when the backdrop setting is above zero), **36 camera moves**, **69 screen effects**, **27 transitions** and **130 decorations**, with five switches on the lyrics page (holds, text looks, camera moves, screen effects, transitions).
- **Lighter to run:** the picture is not drawn or uploaded while the panel can't be seen (behind you, out of view or faded out); only what changed is uploaded (a still hold sends nothing); the effects reuse their scratch pictures; and backgrounds that never change are drawn once and only faded.

## 0.9.13 (dev build)

- **Lighter lyric video.**
  - The picture is no longer drawn or uploaded while the panel can't be seen (behind you, out of the view or faded out). The first picture is still made right away.
  - Only what changed is uploaded: a still hold sends nothing, and a moving line sends only the rows and spans that differ, instead of re-writing every pixel each step.
  - The screen effects, camera moves and transitions reuse their scratch pictures instead of allocating full-size copies every frame, and read the pixels directly.
  - Backgrounds that never change (seigaiha, asanoha, grids, stripes, split screens, skyline, mountains and others) are drawn once and then only faded.
- Not yet tried in a real game.

## 0.9.12 (dev build)

- **Face me and follow-the-opponent now turn in three dimensions.** Before, the panel only swung left and right and always stood upright; now it tilts too, so its front points straight at your eye when you look from above or below (its top stays as upright as that allows). Face me turns on the spot where the panel is; in Follow the panel stays beside the opponent and keeps turning to face you.
- **Follow never overlaps the opponent.** The fit-to-screen clamp could push the panel back over them. The clearance is now measured on the screen with the panel's real, turned shape and takes priority: it snaps clear rather than gliding through, and if there's no room on its side it goes to the other side.
- Not yet tried in a real game.

## 0.9.11 (dev build)

- **The rest of the effects.** Everything else from the original lyric video is in now, as condensed re-creations (simpler drawing, same names and ideas). Each line gets a mix picked by the look's taste:
  - **144 ways in and 123 ways out** in all (50 and 37 more): cut, whole-line slides, flip, split flap, loading bar, matrix rain, hatch and brush reveals, ink drop, bubbles, clock wipe; exits such as glass break, matrix, snake, eraser, scorch, RGB split, shock and flood; plus the kinetic and typographic sets (word slam, hinge drop, inertia, dive, launch, close gap, key first or last, retype, to dot, to index, fold).
  - **52 holds** for while the line is up (jitter, breathe, wave, heartbeat, jelly, echo trail, pluck, cursor and more).
  - **62 text looks**: outline, double outline, extrude, long and hard shadow, glow, neon, chrome, rainbow, halftone, stripes, hatch, marker, highlight, karaoke fill, ransom, reflection, sticker and others.
  - **66 backgrounds** (patterns such as seigaiha and asanoha, skies, skyline, mountains, waves, rain, snow, film strip, VHS, retro grid, split screens and more). They only show when the backdrop setting is above zero, so they don't cover the world by default.
  - **36 camera moves** over the whole picture (pushes, pans, rolls, shakes, snaps, whip, crash zoom, vertigo).
  - **69 screen effects** (slice, block, invert, flash, mosaic, chroma, bloom, posterise, static, CRT off, ripple and more) and **27 transitions** into a line (wipes, iris, doors, blinds, checker, push, whip, spin, ink blob, pixelate...).
  - **130 decorations** (the weighted list the styles already name): marks, stamps, weather, interface bits, Japanese ornaments, paper and desk objects.
  - Five new switches on the lyrics page: holds, text looks, camera moves, screen effects, transitions. The horror versions of all of these only come up in the horror styles.
- Not yet tried in a real game. Some of the condensed ones are rough, and a few (such as the ruby ones) are not included.

## 0.9.10 (dev build)

- **Face me.** A placement option for the Fixed panel: it keeps turning to face you as you move. It runs for a share of each line (100 % is the whole time, 50 % the first half) and/or a number of seconds (1 s is one second from the start of the line); after that it stays at the angle it had. If both are set, whichever ends first wins.
- **Move with me.** The same two inputs for another option: the panel is carried along with you as you walk, then stays where it is.
- **Eleven more layouts** (66 in all) from the typography set: scale steps, justified lines, index table, split type, erosion, vertical ruler, full-width tracking, character count, margin, rotated block and square setting.
- **Thirty-four print and paper-object layouts** (100 in all): magazine spread, headline and lead, contents, footnote, proofreading, numbered list, poster, Swiss grid, dictionary, ema, ransom note, newspaper, record, cassette, book spines, instant photo, stamp sheet, postcard, letter paper, calendar, lantern, route map, station sign, noren, tanzaku, omikuji, hanging scroll, shoji, clapperboard, warning label, price tag, name tag, sticky notes and karuta. These are condensed re-creations: the same ideas and names, with simpler drawing than the originals.
- **Thirty-four playful and faux-3D layouts** (134 in all): cube, cylinder, flip cards, accordion, flag, ribbon, pendulum, pile, blocks, balloons, magnets, tiles, bulb sign, LED scroll, billboard, speech bubbles, crossword, word search, puzzle, shadow play, kaleidoscope, dominoes, burst lines, fisheye, brick wall, origami, zipper, slice stack, glitch grid, mosaic, mask reveal, contour, halftone and stencil. Condensed re-creations like the paper set; dominoes and the LED scroll are rough.
- **Forty-nine more layouts** (183 in all): spiral, drop cap, justified block, frame, speech bubble, perspective, comic panels, film strip, ticket, bouncing letters, bubbles, concentric words, big and small columns, end roll, crossing bands, curtain, depth stack, dot matrix, elastic, equaliser, flip board, mixed vertical and horizontal, hanging letters, single-kanji focus, keycaps, neon, orbit, letter rain, slot machine, split halves, stickers, tape, tunnel, line focus, type specimen, word cloud and repeated zoom; and twelve uneasy found-footage ones (flashlight, door gap, wall writing, CCTV, spirit board, missing poster, one wrong letter, rising dark, redacted file, static TV, spirit photo, wrong shadow). Condensed re-creations again. The ruby layout is not included because it needs readings the mod does not have.
- **Styles use the new layouts as the original did.** Each layout now has its own usual weight, and a style's own preference replaces it (before, every layout started equal and a style only added to it). Fifteen more styles are in the list (27 in all): Sakura, Deep Sea, Sunset Gradient, Forest Notebook, Vaporwave, Newsprint, Synth 80s, Kraft Paper, Candy, Acid, Ink and Vermilion, Gold Night, and three horror ones (Ruins, Late-Night Recording, Cursed Letter). They lean on the new layouts: bubbles and tunnels for the sea, hanging letters and big kanji for Sakura, and so on. The twelve horror layouts only come up in the horror styles.
- **94 ways in and 86 ways out in all** (from 30 and 26): the original's masks, slides, flips, folds, staggers (blur by letter, fade by letter), stamps, springs, light and screen effects (neon on, CRT on, light leak, haze), print and paper (peel, crumple, tear, shred), and exits such as dissolve, burn, vacuum, sand, balloon, rocket, lights off and candle. Styles now find their favourite ways by name, so Sakura leans on blur and fade by letter, Deep Sea on rising and haze, and so on. Condensed: the mask and light effects are approximated with movement, scaling, ghosting and fades.
- **More ways in and out:** 20 new ways in (flip, zoom, slides, swing, elastic, wave, spiral, squash, blink, tumble, shutter, rush, hop, focus, unfold, zip, fall in, tilt, spread) and 18 new ways out (slides, rise, zoom, spin, flip, collapse, blink, melt, swing, wave, blur, tumble, fly off, pop, zip, squeeze, unravel). They are on the lyrics page's lists like the others, so each can be switched off.
- **Credits.** The lyric video's source and the other credits now sit only in the Credits and disclaimer sections (README and website); the licence notice stays bundled with the style table. Internal names changed to match.

## 0.9.9 (dev build)

- **No more border on the panel.** The corner brackets and the labels were the "border"; both are off by default now (switches on the lyrics page).
- **Lyrics are drawn behind entities.** The plane is drawn before the entity layer, so players and mobs appear over it even when it is physically in front of them.
- **More settings:** font, text and accent colour, speed, backdrop, halo, panel roll, gap, frame, HUD, and per-way on/off lists for ways in and out.
- **Sixteen more layouts** (55 in all): split screen, mirror, sideways, edge frame, hanko, genkou, quote, ruler, search bar, chat, notification, and from its typography pack: key glyph between small text, cropped giant type, cross setting, text hidden by a band and ruled lines.
- *Not yet tried in a real game.*

## 0.9.8 (dev build)

- **Lyrics have their own page.** Settings > Music and lyrics now has the on/off switch and an "Open the lyrics page" button, like the Nodes page. The page holds the song and sources (demo, player, online lookup, sync, chat line, folder), the look (style, variation, motifs, new effects, decorations, HUD, colour fringe %, grain %, frame rate), which effects may appear (each layout on or off, All / None) and the placement.
- **Two placement modes.** *Fixed*: placed by the usual rules, then stays at that spot and shape. *Follow opponent*: same rules, but beside the opponent you are fighting, at the same size on screen, and it only changes side when the line is over.
- **Size is a percentage you type** (100 is the old Medium, no upper or lower limit). Opacity, float, distance, height and sideways position are typed numbers too. An old Small/Medium/Large setting is carried over.
- **Fewer boundaries.** Effects can spill past the edge of the picture. "Keep on screen" (shrinking to fit) and "Avoid enemies" are switches now, so large sizes really are large.
- **Eight more layouts** (39 in all): lower-third telop, diagonal corners, staircase, zigzag, rainbow arc, character grid, subtitle bar and news ticker.
- *Not yet tried in a real game.* The picture is drawn on a larger canvas to allow spill, which costs a little more to update.

## 0.9.7 (dev build)

- **The lyric video's layouts, ported.** The music video now uses 31 layouts, translated from the reference source into Java with the same plans and timing: its 17 core layouts (centred, mixed sizes, vertical columns, marquee bands, tiled rows, scattered, ring, wave, huge, labels, condensed, gloss, typewriter, diagonal band, circle, afterimage stack, pill) and its 14 kinetic layouts (slam stack, quarter turn, word swap, dive into a letter, flow and snap, seesaw, type then slam, word jump cuts, loop track, gears, head-on crash, tumbling boxes, vertical to line, drum pads). Each line picks one that suits its length, leaning on the style's taste and away from what was just shown. Long lines are cut into parts of a dozen or so characters, each timed to its words.
- English lyrics keep their spaces in the layouts that run Japanese text together.
- **Still short of the reference:** it has 184 layouts, 125 ways in and 109 ways out; Rainium has these 31 layouts, ten ways in and eight ways out (30 and 26 from 0.9.10). Fonts are the system's sans, serif and monospace (Noto, Yu or Meiryo where present), not the reference's web fonts. Portrait versions of layouts are left out because the picture is landscape.
- *Not yet tried in a real game.*

## 0.9.6 (dev build)

- **Lyrics are a plane in the world now.** Each line is fixed in the world, to the left or right of where you were looking when it started, and it stays there as you walk and look around. If you turn away from it for a moment, or walk far from it, the next spot is in front of you again. It still slides aside rather than cover an enemy, still shrinks to fit the screen, and is still small by default.
- **The music video look is drawn by Rainium itself.** No MCEF Modern or browser is needed any more. It's a re-creation in Java of the reference's look rather than the reference's own engine: its twelve styles' colours, chromatic ghosting, HUD frame, rings, slashes and kinetic type, in nine layouts (centred, stacked, zigzag, arc, orbit, scattered, one big word, typewriter, vertical for Japanese), ten ways in and eight ways out (30 and 26 from 0.9.10). It has fewer layouts and motions than the reference itself. **Japanese motifs** adds a red seal, a brush circle and a vertical katakana tag; **New effects** adds glitch tears.
- The decorations sit a little behind the lyrics, so the picture has depth as you move.
- *Not yet tried in a real game.*

## 0.9.5 (dev build)

- **Lyrics in the world** (Settings > **Music and lyrics**, off until you switch it on): the lyrics of the song playing on your computer appear in front of you, in time with the music. Only you see them.
  - **What's playing:**
    - **Windows:** any player in the volume flyout (Spotify, browsers, Apple Music…).
    - **macOS:** Spotify or Apple Music.
    - **Linux:** any player, through `playerctl`.
  - **Lyrics come from:**
    - Your own `.lrc` files (`config/rainium/lyrics/Artist - Title.lrc`).
    - Copies saved from earlier lookups.
    - **lrclib.net**, only if you switch on **Find lyrics online**. Only the title, artist, album and length are sent.
  - **Music video look:** the lyrics as a lyric video , drawn exactly as the reference draws them, with a **Style**, **New variation**, **Japanese motifs** and **New effects**. the reference's background graphics stay off, so only the lyrics and their decorations appear. It needs the [MCEF Modern](https://modrinth.com/mod/mcef-modern) mod.
  - **Simple look:** the sung line fills in word by word. It's used while the music video isn't available.
  - **Never in the way:**
    - The lyrics never cover the one you're fighting, or the player or monster nearest your aim. They slide to its left or right with a buffer, and shrink if needed.
    - They always fit on the screen and are small by default (Small, Medium or Large).
    - They never move your view or change the world.
    - **Through blocks** decides whether walls can hide them.
  - **Sync**, **Demo song**, **Listen to** (any player or Spotify only), **Song in chat** (only you see it), **Open lyrics folder**, **Clear saved lyrics**.
  - *Not yet tried in a real game.*

## 0.9.4 (dev build)

- **Logic gates, sorted by what they join** (Logic tab):
  - **State gates:** and, or, not, nand, nor, xor, xnor.
  - **Event gates:** either, both, then, without, one of. Both, then, without and one of have a **Tolerance** (how close in time the two events must be).
  - **State + event:** only while, unless.
  - Hold, toggle, on/off, starts, stops and the filters (chance, cooldown, every Nth, combo, delay) are in their own groups.
- **13 more actions**, built from what actions already do, so nothing existing changed:
  - **Visibility:** blink, flicker.
  - **Colour:** colour pulse, glow pulse.
  - **Motion:** pulse, heartbeat, sway, orbit, drift, wobble, roll, shiver.
  - **Effects:** glitch.
  - Sway, wobble and roll pick an axis.
- **New reaction examples:** 21 replace the old ones, such as red flash and shake when hurt, spin while sprinting, ghost fade when you sneak, heartbeat at low health, kill streak orbit, mace slam, pearl blink and a combo that grows.
- **The add menu is tidier:** one line per node, with the description behind an **i** icon (hover it, or click to keep it open), like the rest of Rainium. The same goes for the node panel, the inputs and the Reactions overview.
- **Nocturne ascended has new default settings and ships with its reactions** (6 nodes) on its folder.
- **The tutorial now covers the reactions editor:** 13 steps (was 7). It opens the editor for you and walks through the canvas, the add menu, logic gates, actions, and trying it out and sharing.

## 0.9.3 (dev build)

- **Many more reaction triggers**, with PvP ones first:
  - **PvP events:** mace smash (with how far you fell), smashed by a mace, pearl thrown, pearl teleport, opponent pearled, chorus teleport, wind charge, launched, crystal hit, anchor blast, hit by a projectile, shot a player, disabled a shield, opponent's armour broke, golden apple, killed by a player, close call, double pop.
  - **More events:** sweep attack, kill streak, assist, knocked back, armour broke, splashed, riptide, firework boost, into / out of water, changed dimension, effect gained / ended, block broken / placed, picked up, fishing catch, lightning, chat word.
  - **New states:** falling, opponent's health, opponent near, opponent holding, opponent blocking, opponent looking at you, sleeping, in a cobweb, low durability, few totems left, item cooling down, shield disabled, game mode.
  - **Hit** and **Hurt** can be limited to a kind of damage (melee, projectile, explosion, mace, fall, fire, magic, other).
- **The add menu has a search bar and groups:** each tab (Events, States, Logic, Actions) is split into groups such as PvP, Combat, Damage, Movement, Items and World, with a chip for each; typing searches every node in every tab by name and description.
- As before, a trigger is only watched while a switched-on graph uses it.

## 0.9.2 (dev build)

- **Reactions only watch what's used.** Each check (health changes, jumps and landings, bow shots, level-ups, kills, damage, crits, swings, totem pops, shield events, eating) runs only while a switched-on layer or folder has a graph that uses it. With no reactions anywhere, nothing is watched at all.
- Other players are only watched when a layer with reactions is shown on them; otherwise only you are.

## 0.9.1 (dev build)

- **New: Reactions.** A layer or a folder can react to what happens to the player wearing it. **Edit reactions** (in the layer's or folder's panel) opens a full-screen node editor: wire **events** (hit, crit, hurt, healed, totem pop for you and for your opponent, kill, death, respawn, shield block and break, swing, jump, land, shoot, eat, level up, a timer) and **states** (health, absorption, in combat, on fire, blocking, sneaking, sprinting, moving, gliding, swimming, water, lava, ground, air, riding, holding or using an item, effects, hunger, night, rain, thunder, dimension, biome) through **logic** (both, either, not, only while, stay on for, toggle, on/off, starts, stops, chance, cooldown, every Nth, combo, delay) into **actions** on the layer (show, hide, tint, opacity, glow, rainbow, size, move, rotate, spin, shake, bob, particle bursts). Actions fade in, hold after an event and fade out, each with its own curve (or a custom one with handles).
- Try things without waiting for a fight: fire an event on yourself, or pretend a state is on, and watch the live preview. Ready-made examples to start from.
- Reactions are saved with the layer and travel in exported zips. The editor can also copy them as text, paste them, and save or load `.reactions.json` files.
- **Export layer (zip)** shares a single layer (with its reactions), not only whole folders.

## 0.9.0

Everything from the 0.8.1 to 0.8.12 dev builds, plus:

- **More sample models** in Add > Presets: **Glow halo** (a soft ring with pink sparkles) and **Nocturne** (a moon in a halo with ribbons), in two forms, **Base** and **Ascended**, shown together under one heading. **Eyed wings** is always listed: greyed out with a link to its mod until the mod is found, then it works. A fresh setup starts empty; you add what you want.
- **Sharp pictures** for every sample model, drawn as real textures.
- **Spin:** any layer can turn around an upright axis (Edit > Behaviour > **Spin**, in degrees per second), and **Spin around** picks the centre: the middle of its own model, the player, a body part, or another layer. Nocturne uses it.
- **Fixed:** adding a sample model now replaces an older copy of its files left by an earlier version, which could put a model far from you or make it orbit you.
- **Credits:** the mod's credits (and the README and website) now credit the works some sample models are based on.

From the dev builds:

- **Adaptive Mod Menu button** detection for the tutorial, and Mod Menu or Configure found by label.
- Presets are data-driven: more sample models can be added as a folder with a `set.json`.

## 0.8.12 (dev build)

- **Eyed wings** has a picture now (dimmed until its mod is found) and sits at the bottom of the preset list.

## 0.8.11 (dev build)

- **Fixed: a sample model could sit far from you or orbit you.** Adding a sample model now replaces an older copy of its model and texture files left by an earlier version (an old, off-centre mesh combined with the new placement put Nocturne ascended about a block away). Layers you already added keep their old files' settings: remove the old Nocturne and add it again.
- **Nocturne ascended** switches its moon layers off and on again right after you add it, so the moon and its ring draw straight away.

## 0.8.10 (dev build)

- **Spin turns a model around its own middle:** "Itself" (and "Layer: ...") now mean the middle of the model's shape, not the point the model file happens to start from. A model whose file has its origin elsewhere, such as the moon, no longer swings around the player when it spins.
- **Nocturne:** the base form uses the new tuned settings, and the ascended form is rebuilt from it (same parts, placement, spin and fullbright, with its own textures plus the moon ring and ribbon).
- **Sharp pictures for every sample model:** Gold halo, Glow halo and both Nocturne forms have high-resolution pictures.

## 0.8.9 (dev build)

- **Nocturne:** the moon is now a glow instead of a solid layer, the halo sits level (parallel to the ground), and the spin is half as fast. Nocturne ascended is built the same way as the base form: every part turns around its own centre (the moon's), so the two behave alike.

## 0.8.8 (dev build)

- **Spin around:** a spinning layer now turns around a centre you choose: itself, the player, a body part, or another layer (Edit > Behaviour > Spin around). Pick another layer to circle it while that layer stays still.
- **Nocturne:** everything now turns around the moon at half a turn per second, while the moon itself stays still.

## 0.8.7 (dev build)

- **Sharp sample-model pictures:** the Nocturne pictures are now high-resolution images drawn as real textures instead of coarse pixel blocks.

## 0.8.6 (dev build)

- **Nocturne is one entry with two forms:** a Nocturne heading in Add > Presets with **Base** and **Ascended** underneath, each with a proper picture instead of the rough silhouette.
- **Nocturne is upright and placed properly:** moon and halo the right way up, 20% bigger, at eye level, beside your right arm and half a block behind you.
- **New: Spin.** Any layer can turn in place around its own upright axis (Edit > Behaviour > Spin, in degrees per second). On for Nocturne; set it to Off to keep it still.

## 0.8.5 (dev build)

- **New sample model: Nocturne** (a moon inside a glowing halo with ribbons), in two forms shown side by side in Add > Presets: the base form and the glowing Ascended form.

## 0.8.4 (dev build)

- **Eyed wings is always listed:** without the mod it is read from, the preset is greyed out with "Needs mod"; clicking it opens the mod's page. Keep the mod disabled: Rainium finds it in the `mods` folder either way. It ungreys as soon as the mod is found.

## 0.8.3 (dev build)

- **Fresh installs start empty:** the Gold halo is no longer added (switched off) on the first launch; it is only offered in the Add tab, like the other sample models. Existing setups are unchanged.

## 0.8.2 (dev build)

- **New sample model: Glow halo.** A soft glowing ring over the head with pink sparkles, in Add > Presets. Presets are now data-driven, so more sample models can be added the same way.

## 0.8.1 (dev build)

- **Tutorial:** the Mods and Configure highlights are found in more ways, so they keep working if Mod Menu's labels or layout change. If neither is found, the card still says what to click.

## 0.8.0

Everything from the 0.7.1 to 0.7.10 dev builds, plus:

- **First-run tutorial:** a short tour offered on the main menu the first time you start the game. It points you to Mods, then walks through the editor in seven steps (adding models, placing them, layers, particles with Hue and Tint, who sees it). Skip it from any step; replay it from **Settings > Replay tutorial**. It only shows once; the flag is saved in the rainium folder (`tutorial.state`).
- **What's new popup:** each main release shows one popup on the main menu the first time you start the game after updating.

From the dev builds:

- **Folders and zips:** drop a folder or a .zip of models into the rainium folder and it shows in Add > Your models. One click converts every model inside and assigns each its texture (from the OBJ's material file, a texture inside a glTF/GLB, or the closest file name), in a folder named after it.
- **Dropdowns** replace the ‹ › lists, and a small **i** beside each setting explains it (hover or click).
- **Editor look:** Rainium's own fonts (Archivo and Inter), the website's blues in the layer list, proper Undo, Redo and Showing icons, capture settings under the Rec button, and Privacy folded away at the end of Settings. No background animation or tab transition.
- **Faster editor:** translations, measured text, part names and Motion presets are remembered instead of recomputed every frame.
- Players are no longer given a fresh copy of the layer list every frame in the world.

## 0.7.10 (dev build)

- **Tutorial text:** emphasised words are now a lighter cyan instead of Minecraft's bold, which left small gaps in the letters and uneven spacing.

## 0.7.9 (dev build)

- **First-run tutorial.** The first time you start the game with Rainium, the main menu offers a short tour (skip it any time, from any step, with a confirmation). It starts on the main menu by pointing at **Mods**, follows you to Rainium, then walks through the editor in seven steps with a "Step n / 7" progress bar: finding Rainium, the editor's four areas, adding models (your own files, folders and zips, and the Gold halo), shaping and placing, managing layers, particles with Hue and Tint, and who sees it.
- It only shows once. The flag is saved in the rainium folder (`tutorial.state`), so updates and Undo never bring it back. **Settings > Replay tutorial** runs it again.
- **What's new popup:** every main release (x.y.0) shows one popup on the main menu the first time you start the game after updating.

## 0.7.8 (dev build)

- **Folders and zips are detected automatically.** Drop a folder or a .zip of models into the rainium folder and it appears in the Add tab's "Your models" list. One click unpacks it (zips go to `imports/`), converts every .obj, .gltf and .glb inside, matches each model to its texture, and adds them as layers in a folder named after it.
- **Textures are assigned for you:** an OBJ's own material file (`map_Kd`) is followed first, a texture embedded in a glTF/GLB is used as is, and otherwise the closest file name wins (`dragon.obj` with `dragon_diffuse.png`). Normal, specular, glow and similar maps are never picked as the colour texture. A model with several materials is split per material, each with its own texture. JPG and similar textures are converted to PNG.
- Models clearly not sized in blocks are fitted to two blocks across. Anything that couldn't be matched or read is listed in the game log.
- Zips are unpacked safely: only model and image files, nothing written outside the folder, with limits on size and file count.

## 0.7.7 (dev build)

- **Showing icon** is centred in its circle (the Undo and Redo icons use the same exact centring).
- **Caching, with no change in behaviour:** translations, shortened and measured label text, styled text, a model's part names (rechecked once a second), and the Motion presets are remembered instead of recomputed every frame. Players are no longer given a fresh copy of the layer list on every frame in the world.

## 0.7.6 (dev build)

Built from 0.7.3. This replaces 0.7.4 and 0.7.5, which had performance problems in the editor.

- **Dropdowns:** every setting you used to step through with ‹ › (style, model, texture, step size and the rest) is now a dropdown listing all the choices. The scroll wheel still steps through them.
- **Info buttons:** an "i" beside a setting's name shows its explanation when you hover it; click to keep it open. These replace the old hover tooltips on those rows.
- **Undo, Redo and Showing icons** are now proper icons (from Lucide), centred in their keys.
- **Removed** the background caustics and the tab-change animation; tabs switch instantly.
- No thumbnails were added.

## 0.7.3 (dev build)

- **Rainium's own fonts everywhere in the editor:** all text now uses the website's fonts (Archivo for titles and buttons, Inter for everything else, both under the SIL Open Font License). Resource-pack fonts and Minecraft's pixel symbols no longer mix in; arrows and markers are drawn as shapes or come from Inter.
- **Lighter layer list:** the rows are the site's blue, and the selected one is brighter, so its dark letters stay readable.
- **Capture settings moved to the Rec button:** the small arrow on Rec opens a card with Size, Frame rate, Spin and Open captures folder. They're no longer in Settings.
- **Privacy** is folded away at the end of Settings; click its heading to open it.
- **Livelier water:** the background caustics now shift and re-form as they drift, like the website's.
- **Tab transition:** switching between Edit, Add and Settings slides the new tab in behind a quick white wipe.

## 0.7.2 (dev build)

- **The website's font:** tabs, headings, buttons and layer names use Archivo Condensed Black Italic, the font on the Rainium site (bundled under the SIL Open Font License).
- **Water caustics:** faint light from the water's surface drifts across the editor's background.
- **Brighter outside a world:** opened from the mod list, the editor now shows Minecraft's menu panorama behind a lighter blue, instead of a dark empty screen.
- **Updater:** more reliable on networks where the check timed out. It uses an older, more compatible connection (HTTP/1.1), waits longer, tries once more before giving up, and says which step failed.

## 0.7.1 (dev build)

The first step of the editor's new look, after the Rainium website and Persona 3 Reload's menus. Every setting is still where it was.

- **Look:** the site's deep blue, cyan, red and white. The game behind the editor is blurred (it follows Minecraft's Menu Background Blur setting), and the open tab's name sits huge and faded in the background.
- **Selection:** the open tab and the selected layer get the site's triangle: a white triangle with a red twin that stabs in, with the letters turning red inside it.
- **Tabs** moved to the top bar next to the title; **Showing**, **Undo**, **Redo** and **Done** sit on the right as button hints.
- **Layer list:** slanted dark ribbons; the row under the mouse gets a cyan bar.
- **Panels and headings:** the settings panel is see-through blue glass with a white border and a cut corner. Section headings are white name tags.
- **Settings rows:** values sit in dark rounded pills, and the row under the mouse turns white with a red line, as in the game's settings. Switches show **On / Off**.
- **Buttons:** slanted, in bold italics; **Picture** and **Rec** too.

## 0.7.0

Everything from the 0.6.1 to 0.6.4 dev builds, plus:

- **Minecraft 26.2** is supported, alongside 26.3 and 1.21.11. Each release has a jar for each version, and the in-game updater picks the one for your game.

From the dev builds:

- **Tint**, next to Hue on the Edit tab: colours a whole layer towards any colour, at the strength you choose. Hue shifts the texture first, then Tint colours the result.
- **Flashback replays:** layers set to **Just me** show on you, not on the replay camera. Rainium works out which recorded player is you (your account name, the only player with a recorded hotbar, or the player nearest the camera at the start), or you can choose: **Settings > Visibility > Also me** takes entity UUIDs, and **Players here** has a **+ Me** button next to each recorded player.
- **Start angle** for particle layers: every particle can start upright, or at a random angle (the default).
- Text fields accept pasting with **Ctrl+V**.

## 0.6.4 (dev build)

- **Flashback replays:** Rainium now recognises Flashback's camera ("Replay Viewer"), so working out which recorded player is you works again when **Also me** is empty.
- **Also me** takes **entity UUIDs**, the ones Flashback shows; a pasted account UUID also matches. In a replay, **Players here** lists only the recorded players, not the camera.
- Text fields accept pasting with **Ctrl+V**.

## 0.6.3 (dev build)

- **Also me** in Settings > Visibility: player UUIDs that count as you, so they get your **Just me** layers, for example yourself in a Flashback replay. **Players here** lists the players around you (in a replay, the recorded players) with a **+ Me** button for each; UUIDs can also be typed in.
- When **Also me** is set and you're watching through a replay camera, the editor's preview shows the listed player.

## 0.6.2 (dev build)

- **Flashback replays:** layers set to **Just me** now show on the recorded player instead of the replay camera. Rainium finds you by your account name, or else as the only player whose hotbar was recorded, or else as the player nearest the camera when the replay starts. The editor's preview shows that player too.
- **Start angle** for particle layers: every particle can start upright, or at a random angle as before (the default).

## 0.6.1 (dev build)

- **Tint**, next to Hue on the Edit tab: colours a whole layer towards any colour. Click the colour strip to pick one and set the strength (Off keeps the original colours). Hue shifts the texture first, then Tint colours the result; a tint keeps its colour when you change the hue.

## 0.6.0

- **Minecraft 1.21.11** is supported alongside 26.3, with every feature, including pictures and recordings. Each release has a jar for each version (`rainium-<version>+26.3.jar` and `rainium-<version>+1.21.11.jar`), and the in-game updater picks the one for your game.

## 0.5.1 (dev build)

- **Minecraft 1.21.11** is supported alongside 26.3, with every feature, including pictures and recordings. Each release now has a jar for each version (`+26.3` and `+1.21.11`), and the in-game updater picks the one for your game.

## 0.5.0

Everything from the 0.4.1 to 0.4.6 dev builds:

- **Pictures and recordings** of the editor preview, with a transparent background. **Picture** saves a PNG; **● Rec** records numbered PNG frames that video editors import as one clip (or that ffmpeg can turn into a transparent WebM). Both go to `config/rainium/captures`, and each recording's folder name ends with its frame rate, like `_120fps`.
- **Smooth, true-speed recordings.** While recording, the game's clock follows the recording: every frame the game draws becomes the next frame of the clip, exactly one step after the last, whatever your frame rate. The player, emotes from mods like Emotecraft, sway and particles all play at their real speed with no choppiness. The game runs faster or slower than normal until you stop.
- **Settings > Capture**: size (the preview's size on screen, 2× or 4×), frame rate (120 by default, or 60 or 30), spin while recording (off, slow or fast), and a button to open the captures folder.
- The preview moves smoothly between game ticks, so walking and emotes no longer step 20 times a second.

## 0.4.6 (dev build)

- Recordings have no link to real time or your frame rate: every frame the game draws is the next frame of the clip, one exact step after the last, with no waiting to match real time and no jumping to catch up. The only pause is while saving catches up.

## 0.4.5 (dev build)

- Recordings play at true speed with no choppiness, including emotes from mods like Emotecraft. While recording, the game's own clock follows the recording, so everything that animates (the player, emotes, sway, particles) moves exactly one frame's worth between saved frames. If your computer can't keep up, the game runs in slow motion while recording instead of the clip speeding up.
- The preview moves smoothly between game ticks (walking and emotes no longer step 20 times a second).
- Saving uses more processor cores, and limits how much memory waiting frames can use.

## 0.4.4 (dev build)

- Recording folders are named with their frame rate (for example `rainium_2026-10-24_11-40-00_120fps`), so you know what rate to import the frames at.

## 0.4.3 (dev build)

- Recordings default to **120 fps** for the smoothest motion, with 60 and 30 still available in **Settings > Capture**. Higher frame rates take longer to record and use more disk space.

## 0.4.2 (dev build)

- Smoother recordings: a recording now runs on its own clock, so every frame is exactly one step (1/30 or 1/60 of a second) after the last, with no repeated or skipped frames. If your computer can't draw and save fast enough, the preview runs in slow motion while recording, but the saved clip still plays smoothly at full speed.

## 0.4.1 (dev build)

- **Pictures and recordings**: the preview has **Picture** and **● Rec** buttons. Pictures are PNGs with a transparent background; recordings are numbered transparent PNG frames that video editors import as one clip. Both are saved in `config/rainium/captures`.
- **Settings > Capture**: size (screen, 2× or 4×), frame rate (30 or 60 fps), spin while recording (off, slow or fast), and a button to open the captures folder.

## 0.4.0

Everything from the 0.3.1 to 0.3.8 dev builds:

- **Particle emitters**: a new kind of layer that gives off particles, using Minecraft's particle pictures or your own PNGs. Start from Sparkles, Embers, Hearts, Trail, Aura or an empty emitter on the Add tab, then adjust:
  - when they appear (always, while moving, while standing still, or more the faster you move) and how many;
  - where (point, ball, box or ring) and their size over time;
  - direction, speed, spread, gravity, drag, spin and fading;
  - whether they move with you or leave a trail.
- **glTF and GLB import** alongside OBJ, with the same live preview. A texture packed inside a `.glb` is used automatically.
- **Arm and leg attachment points** (left and right arm, left and right leg). Layers on them swing with your limbs, and **Mirrored copy** puts a copy on the other side.
- **Choose who sees each layer**: under **Shown on**, each layer and folder can appear on just you, everyone, other players, listed players or nobody, and on armor stands with the name tags you choose. **Default** follows the folder, then Settings > Visibility, which also gained **Listed players** and **Armor stands**. All of this only changes what you see.
- Exported zips leave out who layers are shown on, so shared sets use the receiver's own settings.
- The Add tab shows a small picture of each preset and model.
- Error messages can be copied (**Copy** on the error banner, **Copy error** in Settings and the import view).
- Player name lists can be separated by commas or spaces.
- Fixed particle layers failing on Windows when using a Minecraft particle picture.

## 0.3.8 (dev build)

- Exported zips no longer include who each layer is shown on (including any player or armor stand names). Adding a shared set uses your own Visibility settings.
- Code cleanup.

## 0.3.7 (dev build)

- **Shown on** for each layer and folder: choose which players (just you, everyone, other players, listed players or nobody) and which armor stands each one appears on. Left on Default, a layer follows its folder, then Settings > Visibility.
- Player name lists can be separated by commas or spaces.

## 0.3.6 (dev build)

- Fixed particle layers failing on Windows with "Illegal char <:>" when using a Minecraft particle picture.
- Error messages can be copied: **Copy** on the error banner, and **Copy error** in Settings and in the import view.

## 0.3.5 (dev build)

- **Particle emitters**: a new kind of layer that gives off particles, with Minecraft's particle pictures or your own PNGs. Start from Sparkles, Embers, Hearts, Trail, Aura or an empty emitter on the Add tab, then adjust when they appear, how many, where (point, ball, box or ring), size over time, fading, direction, speed, spread, gravity, drag, spin, and whether they move with you or leave a trail. Emitters use the same look and placement options as models.

## 0.3.4 (dev build)

- **Show on** has a new choice, **Listed players**: your layers appear on the players you name.
- **Armor stands**: your layers can also appear on armor stands with a chosen name tag (default "Rainium"), for screenshots and displays.
- Both only change what you see.

## 0.3.3 (dev build)

- The Add tab shows a small picture of each preset and model.

## 0.3.2 (dev build)

- The editor imports **glTF and GLB** models as well as OBJ, with the same live preview and options. A texture packed inside a `.glb` is saved next to the model and used automatically.

## 0.3.1 (dev build)

- New attachment points: **Left arm, Right arm, Left leg, Right leg**. Layers on them swing with your arms and legs. With **Mirrored copy** on, a copy goes on the other arm or leg.

## 0.3.0

- New **Include dev builds** switch in Settings > Updates: also installs dev builds (early versions like 0.3.1) automatically. Off by default.
- Fixed the wings' Aura showing on only one wing: it now has a mirrored copy, like the original.
- Gold halo: the rungs ignore world light so they glow in the dark, replacing the two extra glow layers.
- The preset changes apply when a preset is added. For an existing setup, use **Reset to preset** on the Aura and on the halo's Rungs (and remove the halo's old Glow / Rungs glow layers), or add the preset again.

## 0.2.1 (dev build)

- Fixed the wings' Aura showing on only one wing: it now has a mirrored copy, like the original.
- Gold halo: the rungs ignore world light so they glow in the dark, replacing the two extra glow layers.
- Both apply to newly added presets. For an existing setup, use **Reset to preset** on the Aura and on the halo's Rungs (and remove the halo's old Glow / Rungs glow layers), or add the preset again.

## 0.2.0

- First release on GitHub, and a check that automatic updates work: with 0.1.6 installed, the game should download this version and install it when you close it.
- Automatic updates only install main releases (x.y.0). Versions like 0.2.1 are dev builds for testing: published as pre-releases and never installed automatically.

## 0.1.6

- Cleaner editor with less text:
  - Layers in the list take one line each.
  - Duplicate, Copy style and Paste style share one row; Remove and Reset to preset moved to the bottom of the layer's settings.
  - Explanations that were always on screen are now tooltips (hover a button or setting).
- Motion is now a single **Feel** choice (Still, Calm, Normal, Lively, Bouncy). Turn on **Fine-tune** to see every motion setting.

## 0.1.5

- Small cleanup: removed leftover text and files that were no longer used.

## 0.1.4

- Automatic updates: once per launch Rainium checks its GitHub releases for a newer version built for the running Minecraft version, downloads and verifies it, and installs it when the game closes. Settings > Updates has the switch, the status and a "Check for updates now" button.
- Jars are now named `rainium-<version>+<minecraft>.jar`.

## 0.1.3

- The editor is recoloured to match the icon: night navy, cloud lavender and rain cyan.
- The Gold halo preset has a soft glow over the whole halo and a strong glow on its rungs (new installs, or Reset to preset).
- Fixed the wings' Aura not showing: glow textures with no transparency information are now shown by their brightness.
- With Mod Menu installed, Rainium's "Configure" button in the mod list opens the editor, and closing it goes back to the list.

## 0.1.2

- The bundled Gold halo is installed on first launch but starts switched off. Click its folder's switch in the layer list to show it.

## 0.1.1

- **Hue** replaces the tint swatches: it shifts the texture's colours around the colour wheel (−180° to +180°), with a stepper, typed values and a strip to click. Saved as `"hue"` in `layers.json`.
- All text the mod shows can be translated (`assets/rainium/lang`).
- The Gold halo now comes with the mod as an example preset.
- The Eyed wings preset is only listed when a compatible wing mod is installed.

## 0.1.0

First version under the Rainium name.

- In-game editor (K or `/rainium`) with a live player preview, undo/redo, tooltips, and typed values for every number.
- Layers render any JSON mesh with a texture, tint, render style, opacity, anchor, offset, rotation, scale, mirroring and sway physics.
- Folders: show or hide, resize, move and style every part of a model at once. Each folder has its own motion strength.
- OBJ import with live preview. A model with several parts becomes a folder.
- Presets: Gold halo and Eyed wings.
- Export a folder as a zip, and add shared sets from other installs.
- Hot reload of `layers.json`, meshes and textures. On errors, the last working setup stays on screen.
- Privacy: folder paths shown in the editor replace the computer's account name with the in-game name, a custom name or `~`. Logs always use `~`.
