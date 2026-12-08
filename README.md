<p align="center">
  <img src="https://raw.githubusercontent.com/raincandyfx/rainium/main/docs/og.jpg" alt="Rainium: OBJ, glTF and GLB, Fabric, client side, free and open source">
</p>

<p align="center">
  Any 3D model- objs, gltf, glb- now in Minecraft as a cosmetic. Away with painful blockbench conversions and import anything, with textures, materials, glows, and particles. Completely client side and customizable, for Fabric on the latest version.
</p>

<p align="center">
  <a href="https://github.com/raincandyfx/rainium/releases/latest"><b>Download the latest version</b></a>
</p>

<p align="center">
  <img src="https://raw.githubusercontent.com/raincandyfx/rainium/main/docs/img/readme/characters.png" alt="Five players wearing Rainium cosmetics: a golden halo, dark red wings, a floating pod, a long red spear and a small doll">
</p>

> Feedback and bug reports are welcome in [Issues](https://github.com/raincandyfx/rainium/issues).

## What it does

- **Wear any 3D model.** Put wings on your back, a halo behind your head, a tail, ears or anything else. Import your own OBJ, glTF or GLB models right in the game.
- **Edit it live.** Press <kbd>K</kbd> and change textures, colours, glow, size, position and angle while watching your player update in real time. Everything saves automatically, and Undo is always there.
- **Natural movement.** Cosmetics trail behind you as you run and turn, and sway gently when you stand still. You can make each one as bouncy or as still as you like.
- **Wear it anywhere.** Attach each part to your body, head, arms or legs. Parts on your limbs swing with them, and a mirrored copy puts one on each side.
- **Particles.** Sparkles, embers, hearts, trails and auras, or your own particles from any PNG.
- **Pictures and recordings.** Save a transparent picture of your look, or record it as a smooth clip for videos.
- **Group parts into folders.** A model made of several parts stays together: switch it on or off, resize it or move it in one go.
- **Recolour with Hue and Tint.** Shift a texture's colours around the colour wheel, or tint the whole layer towards any colour, without editing the image.
- **Drop in folders and zips.** A folder or a `.zip` of models put in the rainium folder shows up under **Add > Your models**; one click converts every model inside and gives each its texture.
- **Reactions.** Layers and folders can react to what happens to you: flash when you're hurt, glow in combat, spin while you sprint, show when your opponent pops a totem. Wire it up in a node editor with events, states, logic gates and actions.
- **Lyrics in the world.** The lyrics of the song playing on your computer, as a lyric video on a plane in the world: 183 layouts, 27 styles and a huge set of motion and screen effects, placed fixed, beside your opponent, or turning to face you.
- **A tour to start.** A short tutorial on the main menu (it covers the editor, lyrics and reactions) the first time you play (replay it any time in Settings), and a "what's new" popup after each main update.
- **Share your look.** Export a folder as a zip, and a friend can add it from the editor.
- **Just for you, or for everyone.** On any server, Rainium only changes what *you* see, and other players' setups never affect yours. When the server runs Rainium too (Fabric mod or Paper plugin), players with Rainium see each other's cosmetics, and the server can give out its own (with LuckPerms permissions).
- **Keeps itself up to date.** New versions for your Minecraft version are downloaded and installed when you close the game (you can turn this off).

<table>
  <tr>
    <td width="50%"><img src="https://raw.githubusercontent.com/raincandyfx/rainium/main/docs/img/textures.png" alt="One model's colour, normal and detail textures"></td>
    <td width="50%"><img src="https://raw.githubusercontent.com/raincandyfx/rainium/main/docs/img/glow.png" alt="A pink halo glowing above a player at night"></td>
  </tr>
  <tr>
    <td align="center"><b>Any texture</b><br>Any PNG, with hue, tint and opacity.</td>
    <td align="center"><b>Real glow</b><br>Glowing parts ignore world light.</td>
  </tr>
</table>

## Installing

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft **26.3**, **26.2** or **1.21.11**, plus [Fabric API](https://modrinth.com/mod/fabric-api).
2. From the [latest release](https://github.com/raincandyfx/rainium/releases/latest), download the jar for your Minecraft version (`rainium-<version>+26.3.jar`, `rainium-<version>+26.2.jar` or `rainium-<version>+1.21.11.jar`) and put it in your `.minecraft/mods` folder. (The `-sources` jars are source code, not the mod.)
3. Launch the game and press <kbd>K</kbd>.

[Mod Menu](https://modrinth.com/mod/modmenu) is optional; with it, Rainium's **Configure** button opens the editor too.

## Getting started

**Open the editor** with <kbd>K</kbd> (you can rebind it in Controls), the `/rainium` command, or Mod Menu.

**Try a sample model.** Open the **Add** tab and press **Add** on the Gold halo, the Glow halo or Nocturne. Click the square next to a layer in the list on the left to show or hide it.

**Add your own model.**
1. Click **Open rainium folder** (on the Add or Settings tab) and drop in your `.obj`, `.gltf` or `.glb` file, plus its `.png` texture if it has one (a texture inside a `.glb` is picked up automatically).
2. On the **Add** tab, click your model. A live preview appears on your player while you adjust its size, orientation and position.
3. Click **Add as layer** (or **Add as folder** if the model has several parts).

**Make it look right.** Select a layer on the left, then use the **Edit** tab:
- **Look:** texture, style (solid, see-through, glow), hue, tint and opacity.
- **Placement:** what it's attached to (body, head, body without leaning, or an arm or leg), size, position and angle.
- **Behaviour:** a mirrored copy (model one wing, get two), swaying with movement, hiding while gliding.
- **Shown on:** which players and armor stands this layer appears on.

Hover over any setting's name for a short explanation. Click any number to type an exact value, and use **Undo** / **Redo** in the top bar (or <kbd>Ctrl</kbd>+<kbd>Z</kbd> / <kbd>Ctrl</kbd>+<kbd>Y</kbd>).

**Hide everything quickly** with the **Showing** switch at the top of the editor.

## Models from other programs

The in-game import reads **OBJ**, **glTF** and **GLB** files, which nearly every 3D program can export. Blender exports work with the default settings.

You can also drop a whole **folder** or a **.zip** of models into the rainium folder: it appears under **Add > Your models**, and one click unpacks it, converts every `.obj`, `.gltf` and `.glb` inside and gives each its texture (from the OBJ's material file, a texture inside a glTF/GLB, or the closest matching file name). Zips are unpacked safely, with only model and image files and limits on size and file count.

To convert without opening the game, there are two converters in [`tools/`](tools):
- `obj-converter.html`: open it in your browser, drop in an OBJ and download the result. Your model never leaves your computer.
- `mesh_convert.py`: a command-line converter for OBJ, glTF and GLB (needs Python 3.8 or newer).

Your `config/rainium` folder also has a `README.txt` with the full details: the coordinate system, the mesh file formats and every option in `layers.json`.

## Particles

<p align="center">
  <img src="https://raw.githubusercontent.com/raincandyfx/rainium/main/docs/img/readme/particles.gif" width="320" alt="Hearts trailing a player flying with an elytra">
</p>

Besides models, a layer can be a **particle emitter**. On the **Add** tab, start from **Sparkles**, **Embers**, **Hearts**, **Trail**, **Aura** or an **Empty emitter**, then fine-tune it on the Edit tab:

- **Picture:** one of Minecraft's particles (flame, sparkle, heart, note, smoke, petal and more) or any PNG you put in the rainium folder. Style, hue, tint and opacity work like on models.
- **When and how many:** always, only while moving, only while standing still, or more the faster you move; how many per second and how long each lasts.
- **Where they appear:** a point, a ball, a box or a ring around the attachment point, at any size. Attach emitters to your body, head, arms or legs like any layer.
- **How they move:** direction, speed, spread, gravity (negative floats up), drag and spin, plus size over time and fading out. **Start angle** makes every particle start upright, or at a random angle.
- **Move with me:** particles either travel along with you or stay where they appeared, leaving a trail.

## Presets

| Preset | |
|---|---|
| **Gold halo** | Offered in the Add tab (a fresh setup starts empty). Its rungs glow in the dark. |
| **Glow halo** | A soft glowing ring over the head with pink sparkles. |
| **Nocturne** | A moon in a halo that turns in place beside your right arm, in two forms (**Base** and **Ascended**) shown under one heading. |
| **Eyed wings** | Greyed out (with a link to the mod's page) until a compatible wing mod is in your `mods` folder (keep it disabled, it crashes Rainium while enabled). Its files are read from that mod. |

Any layer can **Spin** (Edit > Behaviour): it turns around an upright axis at the speed you set, in degrees per second. **Spin around** picks the centre: the middle of the layer's own model, the player, a body part, or another layer (which makes it circle that layer while the other one stays put). In a set file: `"spin": 180, "spin_center": "layer:Moon"` (or `"anchor:head"`). Nocturne uses it: the parts turn slowly around their middle, and the moon turns the other way.

You can add a preset again at any time from the **Add** tab, and **Reset to preset** puts a part back the way it came.

## Reactions

A layer (or a whole folder) can react to what happens to the player wearing it: show for a few seconds when your opponent pops a totem, flash red when you're hit, glow while you're in combat, spin while you sprint. Open it with **Edit reactions** in the layer's or folder's panel. It's a full-screen node editor:

- **Events** (yellow) are moments, in groups:
  - **PvP:** totem pop (yours, and your opponent's: whoever you last hit or who last hit you in the last 15 s), double pop, mace smash, smashed by a mace, pearl thrown, pearl teleport, opponent pearled, chorus teleport, wind charge, launched, crystal hit, anchor blast, hit by a projectile, shot a player, disabled a shield, opponent's armour broke, golden apple, killed by a player, close call.
  - **Combat:** hit (players or mobs, any kind of damage), critical hit, sweep attack, kill, kill streak, assist, swing.
  - **Damage:** hurt (by any kind of damage), healed, knocked back, death, respawn, shield block, shield broken, armour broke, splashed.
  - **Movement:** jump, land, riptide, firework boost, into / out of water, changed dimension.
  - **Items:** shoot, eat or drink, effect gained / ended, block broken / placed, picked up, fishing catch, level up.
  - **World:** lightning nearby, a chat word, every few seconds.
- **States** (blue) are true for a while: health, absorption, on fire; in combat, blocking, falling; your opponent's health, distance, held item, shield, and whether they're looking at you; sneaking, sprinting, moving, gliding, swimming, in water or lava, on the ground, in the air, riding, sleeping, in a cobweb; holding or using an item, an effect, hunger, low durability, few totems left, an item cooling down, shield disabled; night, rain, thunder, a dimension, a biome, game mode.
- **Logic** (purple) combines and shapes them, in groups:
  - **State gates:** and, or, not, nand, nor, xor, xnor.
  - **Event gates:** either, both, then, without, one of. Both, then, without and one of have a **Tolerance**: how close in time the two events must be.
  - **State + event:** only while, unless.
  - **Convert:** stay on for, toggle, on/off, when it starts, when it stops. **Filter:** chance, cooldown, every Nth, combo, delay.
- **Actions** (pink) change the layer: show, hide, tint, opacity, glow, rainbow, size, move, rotate, spin, shake, bob, blink, flicker, colour and glow pulses, pulse, heartbeat, sway, orbit, drift, wobble, roll, shiver, glitch, and particle bursts on particle layers. Each fades in, holds (after an event) and fades out, with a curve for each way in and out (ease in/out, overshoot, elastic, bounce, step, or a custom curve with handles).

The add menu has a search bar (type to search every node) and a chip for each group. Drag from an output to an input to wire nodes; drop a wire on empty space to add a node already wired. ▶ on an event fires it on you, and the square on a state pretends it's on, so you can try things in the live preview. Hover or click an **i** for what a node does. There are ready-made examples to start from, and the tutorial (Settings > Replay tutorial) walks through the editor.

Reactions are saved with the layer, so **Export as zip** (and **Export layer**) carry them. **File** in the editor copies them as text, pastes them, or saves and loads `.reactions.json` files in `config/rainium/exports`. Your reactions show on everyone your layer is drawn on, each reacting to what happens to them; a few things (effects, hunger, eating, level-ups, durability, cooldowns, totems left, block breaking and placing, dimension changes) are only known about you.

## Lyrics

Rainium can show the lyrics of the song playing on your computer as a plane in the world, in time with the music. Switch it on in **Settings > Music and lyrics**, then press **Open the lyrics page** for everything below. Only you see the lyrics.

- **What's playing:** on Windows, any player that shows in the volume flyout (Spotify, browsers, Apple Music...). On macOS, Spotify or Apple Music (macOS asks once to let Minecraft read them). On Linux, any player through `playerctl`. **Listen to** can be limited to Spotify.
- **Where the lyrics come from:**
  - Your own `.lrc` files, named `Artist - Title.lrc`, in `config/rainium/lyrics`.
  - Lyrics saved from an earlier lookup.
  - **lrclib.net**, a free lyrics site, but only if you switch on **Find lyrics online**. Only the song's title, artist, album and length are sent.
  - **Unsynced lyrics** (on by default): when a song only has lyrics without times, they're shown anyway, paced over the length of the song with a quiet start and end and a pause at each blank line. The timing is a guess, so the status says so; line it up with Sync or the keys below. **Look this song up again** retries after you add a file.
- **Sync** moves the lyrics earlier or later. **Demo song** plays a short built-in song (lyrics only) so you can try the looks without music. **Song in chat** adds a line to your chat (only you see it) when the song changes. **Open lyrics folder** and **Clear saved lyrics** are on the page too.
- **Fade when paused** (on by default) fades the lyrics out a moment after you pause the music. **In a fight** shows, dims or hides them for a few seconds after you hit or are hit by something. **Hide with F1** hides lyrics in the world with the rest of the HUD.
- **Keys and commands:** Controls has three keys, unbound until you bind them: lyrics on/off, and 0.25 s sooner or later (a note over the hotbar shows the new offset). From chat: `/rainium lyrics` shows the song and offset, and `/rainium lyrics on|off|toggle|earlier|later|offset <seconds>|again` does the rest.

### The two looks

- **Music video:** the lyrics as a kinetic-type lyric video, drawn by Rainium itself, so there's nothing else to install.
  - **27 styles**, each with its own colours and taste: Sakura, Deep Sea, Sunset Gradient, Forest Notebook, Vaporwave, Newsprint, Synth 80s, Kraft Paper, Candy, Acid, Ink and Vermilion, Gold Night and more, with three horror ones (Ruins, Late-Night Recording, Cursed Letter). **New variation** reshuffles a look, and each line picks what suits its length and what was just shown.
  - **183 layouts:** centred, stacked, zigzag, arc, orbit, vertical, marquee, ring, typewriter and other core and kinetic ones; typography (scale steps, justified lines, index table, split type, vertical ruler...); print and paper objects (magazine spread, ransom note, newspaper, record, cassette, postcard, tanzaku, omikuji, hanging scroll...); playful and faux-3D ones (cube, flip cards, balloons, LED scroll, crossword, kaleidoscope, dominoes...); and twelve found-footage horror layouts, which only appear in the horror styles.
  - **144 ways in and 123 ways out** for the lines, **52 holds** while a line is up, **62 text looks** (outline, extrude, shadows, glow, neon, chrome, rainbow, halftone, marker, karaoke fill, ransom, sticker...), **66 backgrounds**, **36 camera moves**, **69 screen effects**, **27 transitions** and **130 decorations**. Horror versions of all of these only come up in the horror styles.
  - **Japanese motifs** (a red seal, a brush circle, a vertical katakana tag) and **New effects** (glitch tears) are optional.
  - Every layout and every way in or out can be switched off on the lyrics page (with All / None), and holds, text looks, camera moves, screen effects and transitions each have a switch.
- **Simple:** the line being sung, filling in word by word, with the next line under it. It's also shown while the music video is still getting ready.

### Where the lyrics go

Each line is a plane in the world. It stays where it is as you move and look around, is drawn behind players and mobs, and has no border by default (a frame and a HUD are optional). If you turn away from it for a moment, or walk far from it, the next spot is in front of you again. Choose how it's placed on the lyrics page:

- **Fixed:** left or right of where you were looking when the line started, a little in front of you (alternating, or always one side), then it stays there.
  - **Face me:** keeps turning to face you, in all three dimensions: its front points at your eye, so it tilts when you look from above or below, and its top stays as upright as that allows. It runs for a share of each line (100 % is the whole line, 50 % the first half) and/or a number of seconds, then stays at the angle it had. If both are set, whichever ends first wins.
  - **Move with me:** the panel is carried along with you as you walk, for the same two inputs, then stays where it is.
- **Follow opponent:** beside the opponent you're fighting, at the same size on screen, changing side only when the line is over. It also turns to face you in 3D, and it never overlaps them: it snaps clear, and goes to their other side if there's no room.
- **Scatter:** lyrics appear around your crosshair and stay where they appeared (turning away leaves them behind). Three styles:
  - **Typed lines** (like the Lyrics+ mod): each line in Minecraft's font with a soft shadow, wrapped into short rows, typed out letter by letter as it's sung, and shrinking to half and fading where it is when the next line starts.
  - **Words** (Scatter as it was in 1.1.0): each word on its own as it's sung, facing you with a slight tilt, fading a moment later.
  - **Video:** the usual lyric panel, with the video, in a new spot near your crosshair for each line.

  Typed lines and Words have a **colour** (peach, white, your custom text colour, a slow rainbow, a soft colour per line, or a **gradient**: sunset, ocean, aurora, candy, fire, gold or your own two colours, running across each row, down the rows, along the line, or as a moving shimmer), a **font** (Minecraft, Unifont, or one that comes with Rainium: Clean, Serif, Mono, Script, Tall, Retro), **spread** (how far from the crosshair), **fade time** and **shrink as it goes**; typed lines also have **type out**, **shadow**, **keep facing me** and **characters per row**. Distance, size, opacity, float, Through blocks and Move with me apply too.
- **On screen:** the lyrics over the game like subtitles, not in the world: the sung line with up to three lines before and after it, dimmed. **Karaoke** lights the sung part word by word, and the lines **slide up** as the song moves on. Set the **height**, **across** position and **align** (centre, left, right), the **backdrop** band, **shadow**, size and opacity; colour, gradient and font are the same as Scatter's. F1 hides it with the HUD.
- **Keep out of walls** (all modes in the world, on by default): a spot behind a wall is pulled in front of it and shrunk to look the same size, and one buried in the ground is lifted out.

Other settings, all typed numbers: **size** as a percentage (100 is the default; no upper or lower limit), opacity, float, distance, height, sideways position, gap and roll. Also font, text and accent colour, speed, backdrop (backgrounds only show when it's above zero), halo, colour fringe, grain, frame rate, frame and HUD.

### Never in the way

- The lyrics never cover the one you're fighting, or the player or monster you're aiming at. They move to its left or right, with room to spare, and shrink if they must. **Avoid enemies** and **Keep on screen** are switches.
- Effects can spill past the edge of the picture.
- They never move your view or change the world. **Through blocks** decides whether walls can hide them.

### Running light

The picture isn't drawn while the panel can't be seen (behind you, out of view or faded out), only what changed is uploaded each step, and backgrounds that never change are drawn once. You can lower the **frame rate** on the lyrics page.

## Pictures and recordings

The preview in the editor has two buttons in its top corner:

- **Picture** saves a PNG of your player and cosmetics with a transparent background.
- **● Rec** records the preview until you click **Stop**, as numbered PNG frames with a transparent background (`frame_00001.png`, `frame_00002.png` ...).

Both land in `config/rainium/captures` (**Settings > Capture > Open captures folder**). What you see is what you get: set up the angle and zoom first. In **Settings > Capture** you can choose the size (the preview's size on screen, 2× or 4×), the frame rate (120 by default, or 60 or 30) and a slow or fast spin while recording. Recordings always play back smoothly and at true speed at the chosen frame rate. While recording, the game's clock follows the recording instead of real time: every frame the game draws becomes the next frame of the clip, exactly one step after the last, including emotes from mods like Emotecraft. Your frame rate doesn't matter; the game just runs faster or slower than normal until you stop.

Each recording's folder name ends with its frame rate, like `rainium_2026-10-24_11-40-00_120fps`. Video editors such as DaVinci Resolve, Premiere, After Effects, CapCut and Blender import a folder of frames as one clip with transparency (choose "image sequence" and that frame rate). To turn the frames into a single video file with transparency, [ffmpeg](https://ffmpeg.org) can do it from inside the folder:

```
ffmpeg -framerate 120 -i frame_%05d.png -c:v libvpx-vp9 -pix_fmt yuva420p clip.webm
```

## Sharing a look

Open a folder in the layer list and click **Export as zip**. The zip lands in `config/rainium/exports`, with the models and textures it uses. Send it to a friend; they put it in their `config/rainium` folder and add it from **Add > Shared sets**. Your **Shown on** choices (and any names in them) stay with you, not in the zip.

## Menus

Player models on menus show your cosmetics too. On a title screen with a little world of its own, like OneClient's lobby (from PolyPlus), Rainium recognises you by your account, even when the lobby uses a separate camera player. Your cosmetics and reactions go on your player there, and friends shown with you get only what you set to show on others.

## Multiplayer: Rainium on a server

Put Rainium on the server too and players with Rainium see each other's cosmetics. Players without it see nothing different. On servers without Rainium, players can still see each other's cosmetics through the relay (below).

- **Fabric servers:** put the same `rainium-<version>+<minecraft>.jar` (and Fabric API) in the server's `mods` folder.
- **Paper or Spigot servers:** put `rainium-paper-<version>.jar` from the release in the `plugins` folder.

**What each player sees.** On these servers every player wears only what's *attached to them*: the layers they show on themselves, plus the cosmetics the server gave them. Layers you set to show on other people don't draw on them there (they're your own view, not theirs). 

**What's sent, and how often.** Your look is sent as a small list of your settings plus your models and pictures, each by a fingerprint (hash). Every file is sent once: the server, the relay and other players keep what they've had by its hash, across servers and sessions.
- A look that only changes settings (a colour, a size, a reaction) sends only that small list.
- Changing one picture sends that picture.
- Wearing a look again that you wore before sends nothing at all.
- While the editor is open nothing is sent; your look goes out once, when you close it.
- How cosmetics move (physics) and react is worked out on each player's computer from what the game shows of the wearer. None of that is sent, so nothing streams while you play. Lyrics are never sent at all.

**Two modes**, set by the server:
- `own` (the default): each player's own cosmetics, plus the server's.
- `server`: only the server's cosmetics. Players' own layers stay on their own screen.

**Turning players' own cosmetics off.** A server can also turn players' own (client-side) cosmetics off entirely while they're on it, for everyone (`client_cosmetics` off) or for one player (`/rainiumserver lock <player>`). They then don't show at all, not even on the player's own screen; the editor shows them locked with a red padlock. The server can't see, change or delete them, and they show again on other servers.

**In the editor.** Cosmetics the server gives you appear under your layers in their own red **From this server** part of the list. They're the server's, so they can't be edited there.

**The admin panel.** Admins get a **Server** tab in the editor (<kbd>K</kbd>) with everything the commands do: the mode, players' own cosmetics on or off, sharing by default, the largest outfit, send rate and upload cache, reloading, removing installed cosmetics, and for each player online: turning their own cosmetics off, giving or taking each cosmetic, and saving their look as a new server cosmetic.

More server options (in the panel, or `/rainiumserver set`):
- **No cosmetics in some worlds** (`worlds_off`): minigames, arenas and the like. Nobody wears anything there, not even on their own screen. Fabric uses dimension ids (`minecraft:the_nether`, or just `the_nether`), Paper uses world names (`world_nether`).
- **Upload rules** for players' own outfits: the most layers (`max_layers`, 64) and whether particle layers are allowed (`own_particles`). An outfit that breaks them isn't shared, and its owner is told why.
- **A join message** (`join_message`) shown to players with Rainium.
- **Per cosmetic:** everyone wears it (now and later), the name players see, give it to or take it from everyone online.
- **Recent actions:** who changed what, in the panel and `/rainiumserver log`; all of it goes to `actions.log`.

**Server cosmetics.** A cosmetic is a Rainium zip (a folder's **Export as zip**) in the server's `cosmetics/` folder; its file name is its id. Or wear something yourself and run `/rainiumserver install <id> <your name>` to save it as one. Give it with `/rainiumserver give <player> <id>`, or with a permission.

**Permissions (LuckPerms or any permissions plugin).** Unset nodes use the defaults in brackets.

| Node | What it allows |
|---|---|
| `rainium.admin` | `/rainiumserver` (operators) |
| `rainium.upload` | sharing your own cosmetics in `own` mode (everyone; `uploads_by_default` in `config.json`) |
| `rainium.cosmetic.<id>` | wearing the server cosmetic `<id>`, e.g. for a rank (no one; `rainium.cosmetic.*` for all) |

Permission changes show within about ten seconds. On Fabric, LuckPerms is used through the permissions API it ships with.

**Commands:** `/rainiumserver mode own|server`, `list`, `give <player> <id>`, `take <player> <id|all>`, `install <id> <player>`, `remove <id>`, `wearing <player>`, `lock|unlock <player>`, `giveall|takeall <id>`, `everyone <id> on|off`, `rename <id> <name>`, `set <setting> <value>`, `log`, `reload`.

**Files** (in `config/rainium-server/` on Fabric, `plugins/Rainium/` on Paper): `config.json` (mode, `client_cosmetics`, `uploads_by_default`, `max_outfit_kb` = 2048, `max_layers`, `own_particles`, `cosmetics_off_in_worlds`, `join_message`, `send_kb_per_tick`, `upload_cache_mb`), `grants.json` (who was given what, and whose own cosmetics are off), `cosmetics.json` (display names, and which ones everyone wears), `actions.log`, `cosmetics/` and `uploads/` (players' outfits and their files, by hash; the oldest are removed past the cache size).

## Multiplayer: servers without Rainium (the relay)

On a server that doesn't run Rainium, players with Rainium can still see what each other show on themselves. It works like Online Emotes: a few seconds after you join, Rainium connects to the **Rainium relay**, which puts everyone on the same server in one room and shares their looks the way a Rainium server in `own` mode does. As soon as a server turns out to run Rainium itself, the relay is dropped and the server handles everything.

- **Only what's on yourself is shared.** Layers you set to show on other people stay your own view, as on Rainium servers. While the relay is connected, others are drawn with what they wear, not with your layers.
- **Nobody sees your IP address.** Players never connect to each other, only to the relay, which runs on Cloudflare.
- **Nobody can pretend to be you.** The relay checks your account the way a Minecraft server does, through Mojang's session server; your access token never leaves your game. Offline accounts can't use it.
- **Settings > Multiplayer:** **Share without the server** (on by default), the **Relay** address (empty for Rainium's own), and its status.
- **See myself as others see me** (off by default): on a server that shares cosmetics, you're drawn from the copy of your look that came back from the server or relay, uploaded and downloaded exactly as other players get it. Press F5 and what you see is what they see; it's a way to check sharing works without a second player. Your own layers are drawn instead until that copy is of your current look, in singleplayer, and while an editor is open. The line under the switch says which you're seeing.
- **Not in singleplayer**, and not when you host a LAN world.
- **The relay** is a Cloudflare Worker ([worker/](worker/README.md)). It keeps each file once, for everyone, whatever server it was shared on, and forgets files nobody has worn for a month. If it can't be reached, Rainium works as it does without it.

## Updates

Once per launch, Rainium checks this page's releases for a newer version made for your Minecraft version. If there is one, it downloads it, checks it, and installs it when you close the game. Your layers and settings are kept.

You can turn this off, see the status, or check right away in **Settings > Updates**. Checking means your game contacts GitHub, which can see your IP address.

Only main releases (versions ending in **.0**, like 0.7.0) are installed automatically. Releases marked **dev build** (0.7.1, 0.7.2 ...) are early test versions: you can download them by hand from the releases page, or switch on **Include dev builds** in **Settings > Updates** to get them automatically too.

## Privacy

Rainium doesn't collect or send anything about you. Its only network requests are the optional update check above, the relay on servers without Rainium (below), and, if you switch on **Find lyrics online**, looking up the song you're playing on lrclib.net (title, artist, album and length only).

On a server that runs Rainium in `own` mode, the layers you show on yourself (their settings, names, reactions, models and textures) are sent to that server and to the players there, so they can see them. Who else your layers show on, and any names in those lists, are never sent.

On servers without Rainium, with **Share without the server** on, the same is sent to the Rainium relay and to the players with Rainium on that server, along with your account name and UUID (to check it's you) and a hash of the server's address (so the relay knows who's on the same server, without storing which server it is). The relay (on Cloudflare) can see your IP address; other players can't. Turn it off in **Settings > Multiplayer**. Nothing is sent in singleplayer.

When the editor shows a folder path, it replaces your computer's account name with your in-game name, so it's safe to share screenshots. You can choose a different name, or hide it entirely, in **Settings > Privacy**.

## Questions

**Can other players see my cosmetics?**
No. Rainium is a personal, client-side cosmetic, so only you see what you set up. To share a look, send someone your files or an exported zip.

**Can I put my cosmetics on friends or on an armor stand?**
On your screen, yes. In **Settings > Visibility**, **Show on** can include everyone, other players, or a list of player names, and **Armor stands** shows them on armor stands with a name tag you choose (for screenshots and displays). Nobody else sees this.

Each layer and folder can also choose for itself under **Shown on** on the Edit tab, for example wings just on you and a halo on an armor stand named "Display". Left on **Default**, it follows its folder, then Settings.

**Does it work in Flashback replays?**
Yes. In a replay you watch through a camera, so tell Rainium which recorded player is you: open the editor during the replay, go to **Settings > Visibility**, and click **+ Me** next to yourself under **Players here**, or paste the entity UUID Flashback shows for you into **Also me** (<kbd>Ctrl</kbd>+<kbd>V</kbd>). Players listed there get your **Just me** layers. If nobody is listed, Rainium tries to work it out (your account name, the only player with a recorded hotbar, or the player nearest the camera at the start).

**Does it work on servers?**
Yes. It only runs on your side, so it works on any server and nothing needs to be installed there.

**Something looks wrong after I edited a file by hand.**
Rainium keeps showing your last working setup and explains the problem at the top of the editor (and in **Settings**). Fix the file, or click **Reload**.

**Where are my files?**
In `.minecraft/config/rainium/`. **Open rainium folder** in the editor takes you there.

**Can I translate it?**
Yes, please! Copy [`en_us.json`](src/main/resources/assets/rainium/lang/en_us.json) to your language's code (for example `de_de.json` or `pt_br.json`), translate the text on the right of each line, and send it in an [issue](https://github.com/raincandyfx/rainium/issues). `%s` marks where a name or number goes.

## Credits and disclaimer

Some of the sample models that come with the mod, and the models worn in the character recordings on the website, are based on designs from other works:

- **Gold halo**, **Nocturne** (both forms) and **dark red wings** (Eyed wings): *Genshin Impact* (© Cognosphere PTE. LTD., HoYoverse)
- **Floating pod**: *NieR:Automata* (Square Enix)
- **Long red spear**: "[Lance of Longinus](https://skfb.ly/6Rxyq)" by Mr. The Rich, licensed under [Creative Commons Attribution 4.0](http://creativecommons.org/licenses/by/4.0/). The weapon's original design is from *Neon Genesis Evangelion* (© khara)
- **Lyric video look**: a re-creation in Java of [JIZURA](https://github.com/852wa/JIZURA) (MIT License, © 2026 hakoniwa). Its layouts are ported from its source, and its colour palettes and per-style motion preferences are taken from its style table (`assets/rainium/lyricvideo/styles.json`, included with its license). Rainium doesn't run JIZURA itself. The effects are condensed re-creations with simpler drawing than the original; its ruby, title and interlude layouts are not included, and the text uses system fonts instead of its web fonts.
- **Small doll**: a MySekai item from *HATSUNE MIKU: COLORFUL STAGE!* (© SEGA, © Colorful Palette Inc., © Crypton Future Media, Inc.)

The characters in the recordings are animated with emotes by Milyan-SPEmotes, played with [Emotecraft](https://modrinth.com/mod/emotecraft); the animations aren't part of Rainium. One of them is based on the dance from the *HATSUNE MIKU: COLORFUL STAGE!* version of "Heat Abnormal" (song by Iyowa).

Rainium also uses:

- **Fonts:** [Archivo](https://github.com/Omnibus-Type/Archivo) (© The Archivo Project Authors) and [Inter](https://github.com/rsms/inter) (© The Inter Project Authors), both under the [SIL Open Font License 1.1](https://openfontlicense.org); the licence texts are included with the fonts.
- **Scatter fonts:** [Poppins](https://github.com/itfoundry/Poppins) SemiBold, [DM Serif Display](https://github.com/googlefonts/dm-fonts), [Space Mono](https://github.com/googlefonts/spacemono) Bold, [Pacifico](https://github.com/googlefonts/Pacifico), [Bebas Neue](https://github.com/dharmatype/Bebas-Neue) and [VT323](https://github.com/phoikoi/VT323), all under the [SIL Open Font License 1.1](https://openfontlicense.org), taken from [Google Fonts](https://github.com/google/fonts); their licence texts are in `assets/rainium/font/FONT_LICENSES.txt`.
- **Icons:** [Lucide](https://lucide.dev) (ISC License, © Lucide Icons and Contributors).
- **Lyrics lookup:** [lrclib.net](https://lrclib.net), only if you switch on **Find lyrics online**.

On the website: water by [Paper Shaders](https://github.com/paper-design/shaders), and music: "Color Your Night" by Lotus Juice, played from SoundCloud (all rights belong to the artist and the uploader).

Rainium is not affiliated with, endorsed by or connected to any of these companies or the original creators, and all rights to the original designs belong to them. They're shown only as examples of what the mod can display.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

## License

Rainium is open source under the [MIT License](LICENSE).
