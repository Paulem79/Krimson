# Krimson

A library for creating custom blocks in a Spigot/Paper-based Minecraft server environment.

Future library to add UI, custom blocks, custom models + animations + sounds with BDEngine, sounds and more!

The goal of this API is to be fully extendable and customizable to your usage, and always free!
Any contribution is welcome!

## Roadmap

- [x] Custom blocks
  - [x] Item display blocks
  - [x] Noteblock blocks
  - [ ] Mushroom blocks (don't think that's a good idea actually lol)
- [x] Custom models
  - [x] BDEngine
    - [x] "Custom" textures
    - [x] Custom animations
    - [x] "Custom" sounds
  - [x] Blockbench (cubes only, no meshes nor Molang)
    - [x] Custom textures
    - [x] Custom animations, blended and layered
    - [x] Sound, particle and instruction keyframes
    - [x] Locators
- [x] Custom mobs
  - [x] Keyframed attacks
  - [x] Bosses (entrance, boss bar, music, phases, death)
- [x] Custom sounds (variants, streaming)
- [x] Hand-drawn bitmap fonts and animated titles
- [x] Custom GUI
- [x] Custom HUD
- [x] Custom items
- [ ] Custom enchantments?
- [ ] Split into modules
- [ ] Ore generation
- [ ] Localized items/blocks name
- [ ] Ensure two and more plugins using Krimson don't conflict
- [ ] Custom (easy!) recipes

## Animated mobs and bosses

Drop a `.bbmodel` in `assets/<namespace>/`, and time everything in Blockbench: sound and particle keyframes play on their
own, and instruction keyframes call your code. Animations named `idle`, `walk`, `attack`, `hurt` and `death` are picked up
automatically.

```java
MobAttack slash = MobAttack.builder("slash") // the animation's name
        .range(0, 6).cooldown(30)
        // Runs on the "hit" instruction keyframe: retiming the animation never needs a change in code
        .on("hit", attack -> attack.damage(attack.inCone(5.5, 150), 11, 0.9, 0.3))
        .build();

CustomMobs.register("my_boss", key -> CustomMobType.builder(key, IronGolem.class)
        .model(MY_MODEL.getKey(), 1.25F)
        .attribute(Attribute.MAX_HEALTH, 400.0)
        .ai(() -> List.of(
                new TargetNearestPlayerGoal(0, 48.0),
                new AttackPatternGoal(1, 1.0, 12, List.of(slash))))
        .boss(BossSettings.builder(Component.text("My boss"))
                .phase(0.5, boss -> boss.mob().playAction("roar"))
                .build())
        .build());
```

For a complete fight (entrance, hand-drawn title, music, six attacks, phases and death), see
[`CrimsonTyrant`](src/main/java/net/paulem/krimsontest/mobs/tyrant/CrimsonTyrant.java), and try it with
`/custommob spawn crimson_tyrant`.

## Custom GUIs

`/krimson gui` opens the creative inventory for your custom items: vanilla's tabs, search and clicks. Add a tab from
`initUIs()`:

```java
CreativeTabs.register("tin", Component.text("Tin"), PluginItems.TIN_INGOT::getItemStack,
        item -> item.getKey().getKey().contains("tin"));
```

To make your own, extend `CustomGui`. Its look is an image drawn in the title: register it as a glyph of a `BitmapFont`,
and place it with a `GuiCanvas`. The client still draws its own chest behind, so the image must be opaque where it matters.

```java
// With your other fonts, registered from initSounds(): assets/<namespace>/textures/font/shop.png, 176x222 for 6 rows
public static final BitmapFont SHOP = Fonts.register("shop",
        key -> BitmapFont.builder(key).sheet("shop", 222, GuiCanvas.ascent(0), "\uE100").build());
```

```java
public class ShopGui extends CustomGui {
    private int bought;

    public ShopGui(Player viewer) {
        super(viewer, 6);
    }

    @Override
    protected Component title() {
        return new GuiCanvas(PluginFonts.SHOP).draw(0, '\uE100').title(Component.text("Bought: " + bought));
    }

    @Override
    protected void draw() {
        button(22, PluginItems.ONYX_GEM.getItemStack(), click -> {
            bought++;
            refresh(); // redraws the buttons and the title, without moving the mouse
        });
    }
}
```

Open it with `new ShopGui(player).open()`. `TextPrompt` asks the player for a line of text.

## Showcases
![Karmazoth, the Crimson Tyrant, firing shards from its halo](assets/crimson-tyrant.webp)
![Screenshot of the custom block, BDEngine and custom UI](assets/block-bdengine-ui.png)
![Screenshot of blockbench loader, almost finished](assets/blockbench-almost-finished.png)

---

## Credits

The Crimson Tyrant's voice (`tyrant_roar`, `tyrant_growl_*`, `tyrant_hurt_*`, `tyrant_death`) is made from
[80 CC0 creature SFX](https://opengameart.org/content/80-cc0-creature-sfx) by rubberduck, released under CC0.

---

## License

GPL-3.0 license, see [LICENSE](./LICENSE).
