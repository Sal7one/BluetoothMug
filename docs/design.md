# Designing Still

The large number shows the drink's **current** temperature. The ruler and the orange number below it control the **target**. The heat button can turn the heater off without losing the last confirmed setting. The mug opens light and appearance controls. The top badge identifies Demo or Live, and the pipeline sheet shows the last 20 outcomes.

## Light and motion

The four original [landscape backgrounds](../app/src/main/res/drawable-nodpi/) were generated for Still with OpenAI image generation. Dawn and aurora each have portrait and panoramic compositions. [Scene](../app/src/main/kotlin/dev/sal7one/still/Scene.kt) selects by pane aspect ratio, anchors the ledge, and crossfades over 760 ms. It draws the moving birds, water reflections, stars, steam and light separately. Turning off **Animate landscape** freezes the ambient cycle.

[Ceramic](../app/src/main/kotlin/dev/sal7one/still/Ceramic.kt) draws the handle, body, drink, reflections and shadow with paths and gradients. A seeded grain pass gives the finish a little texture. The porcelain switch changes the illustration locally. Only a supported LED selection changes the connected mug. [Glyph](../app/src/main/kotlin/dev/sal7one/still/Glyph.kt) defines the control icons on a 24-unit grid.

## Type and color

- Lora for the reading and headings, DM Sans for controls. Both are bundled under the SIL Open Font License 1.1. See the [Lora notice](../app/src/main/assets/licenses/lora.txt) and [DM Sans notice](../app/src/main/assets/licenses/dmsans.txt).
- Day uses porcelain `#FFFAF4`, ink `#192535` and ember `#B94320`. Night uses midnight `#121D30`, cream `#FFF7ED` and apricot `#FFB47D`.
- The ruler steps by half a degree Celsius. Its accessibility action accepts the displayed unit. Changing units leaves device settings intact.

## Foldables

A compact display scrolls vertically. A wide display places controls beside the landscape. A separating vertical hinge determines the two pane edges. A horizontal hinge puts the controls below the illustration. Invalid hinge bounds during rotation fall back to the available dimensions.

[Phone, cover and unfolded captures](../app/README.md) · [Book and tabletop captures](../README.md#on-a-foldable)
