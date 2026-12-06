# Stones (Fabric, Minecraft 26.3, Java 25)

Build: `gradle build --no-daemon` (needs JDK 25). One jar: `build/libs/stones-1.0.0.jar` -> `mods/` on the server and every client, with Fabric Loader 0.20.1+ and Fabric API for Minecraft 26.3.

Items: Red Stone, Yellow Stone, Green Stone, Black Stone, Blue Stone, Purple Stone, and The Master Of stones.

**Stones only work while they are in the main inventory (the 27 storage slots).** In a hand or in the hotbar they do nothing at all: no effects, no colour, no particles.
In the inventory: Black Stone gives Resistance I, Red Stone Regeneration I, Yellow Stone Strength III. Purple Stone gives Resistance I, Regeneration I and Strength III, and hitting a living entity applies Poison, Weakness II and Slowness II for 15 seconds. Blue Stone adds reach.
The holder gets a glowing outline and name colour in the stone's colour, plus a few square colour dots. The Black Stone is fully black.

The Master Of stones is crafted from one of each of the six stones in any order and grants all stone effects. Its name/outline colour and its ground hitbox change colour every second.

All stones are in the Creative inventory (Tools & Utilities tab).

On the ground every stone shows rising square dots, a coloured box around its hitbox and a coloured outline.

Command: `/stone-drop <stone> <meteors> <waves 1-15> <stoneWave>` where stoneWave is 1-15 (exact wave) or random1-3 / random3-6. `/fake-drop <waves> <meteors>` runs the same show with no stone. Needs op (permission level 2) only.

The meteor that carries the stone lands at a random spot 800-1300 blocks away from every online player (its coordinates are shown on screen); the other meteors still fall near the players.

`/reoipce` (op) removes the meteors that fell: it puts every block they changed back as it was, except the crater of the meteor that carries the stone. `/reoipce all` removes that one too. (Log: stones_meteor_log.txt in the world folder. Blocks someone has rebuilt since are left alone.)

`/nightvision` (everyone) gives the sender Night Vision that never runs out.

Each player's meteors fall one after another, 2-4 seconds apart (never all at the same instant).

## حماية المناطق

الأوامر التالية للمشرفين فقط (صلاحية OP / مستوى 2)، لذلك لا تظهر للاعبين العاديين:

- `/protect x1 y1 z1 x2 y2 z2 اسم_المكان` ينشئ منطقة ثلاثية الأبعاد ويحفظ مالكها في `stones_protections.json` داخل مجلد العالم.
- `/setrulest اسم_المكان الوظيفة allow|deny` يضبط القاعدة. الوظائف: `break`, `place`, `use`, `interact`, `attack`, `ender_pearl`, `wind_charge`, `projectile`, `drop`, `pickup`, `container`.
- `/add-trust اسم_المكان اسم_اللاعب` يضيف لاعباً موثوقاً يستطيع البناء والكسر.
- `/remove-trust اسم_المكان اسم_اللاعب` يحذف اللاعب الموثوق.

داخل المنطقة المحمية يُمنع الكسر والبناء افتراضياً عن غير المالك والموثوقين. قاعدة `deny` تمنع الوظيفة حتى داخل المنطقة، وقاعدة `allow` تسمح بها. بيانات المناطق والمالك والموثوقين والقواعد تبقى بعد إعادة تشغيل السيرفر.
