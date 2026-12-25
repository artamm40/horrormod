Как запустить (Minecraft 1.20.1, Forge 47.x, нужна Java 17)
1. Скачай Forge MDK 1.20.1 с files.minecraftforge.net и распакуй.
2. Удали в нём папку src и скопируй поверх всё из этого архива (с заменой).
3. В папке проекта: gradlew runClient  (тестовый клиент)  или  gradlew build  (jar в build/libs).
4. Для своей сборки рядом с модом в mods нужен GeckoLib 4 (forge 1.20.1).

Команды (нужны читы)
/horror spawn hound    - поставить монстра без ИИ
/horror stalk                    - подкрадывается со спины
/effect give @s horrormod:morok 5 - проверить эффект «Морок»
/horror tracks - следы копыт, ведущие к тебе
/horror mimic - он подражает звукам друга за спиной
/horror stare - животные замирают и смотрят в одну точку
/horror nightmare - пробуждение: двери открыты, факелы гаснут, он стоит рядом
/horror dash - он пробегает перед тобой
/horror breath - дыхание прямо за спиной (обернись)
/horror knocks - перестук по деревьям всё ближе
/horror blackout - в глазах темнеет, а потом он стоит перед тобой
/horror hunt - выскакивает и гонится (скройся с глаз на 3 секунды, и он уйдёт)
/horror flash - молния, и в её свете он стоит рядом
/horror orbit - бегает кругами вокруг тебя
/horror scream - рёв, всё ближе
/horror doors - все двери распахиваются
/horror double - поставить свою копию (убрать: убить, как игрока, или /kill @e[type=horrormod:double])
/horrorvoice off | on - не запоминать / запоминать мой голос (без читов)
/horror anim <название>          - проиграть анимацию у ближайшего
/horror ai                       - вернуть ИИ
/horror peek hound     - выглядывание из-за дерева перед тобой
Ночью монстр иногда выглядывает сам.

Модели и анимации открываются в Blockbench (плагин GeckoLib):
src/main/resources/assets/horrormod/geo, animations, textures/entity

Звуки: проверить — /playsound horrormod:deer.roar hostile @s
(far, fawn, roar, rattle, attack, hurt, flee, death)

Нарастание страха (по одной ступени за каждую ночь):
1 - только крики; 2 - ободранные деревья и туши; 3 - выглядывание и приманка;
4 - морда в окне; 5 - нападение со спины.
/horror stage [0-5]   посмотреть или задать ступень
/horror sign          пометить дерево перед собой
/horror lure          оленёнок плачет в чаще
/horror window        морда в окне (нужно быть в доме)
/horror watch         стоит вдали и смотрит, потом ломает кости и исчезает
/horror cross         медленно проходит вдали
/horrorvoice download  один раз скачать модель распознавания речи (русская, ~45 МБ, нужны читы)
/horror anim break    только анимация ломающихся костей
/horror anim climb    только анимация лазанья
/horror anim crawl    только анимация ползания
Во время погони (/horror hunt) он лезет за тобой вверх и проползает в дыры высотой в 1 блок.

Защита:

Постройки (появляются в лесах и тайге, только в новых чанках):
/locate structure horrormod:cabin   домик охотника
/locate structure horrormod:tower   охотничья вышка
/locate structure horrormod:lair    логово оленя
поставить сразу: /place structure horrormod:cabin

Свет: он нападает и на свету. Ивенты идут по ночам, в темноте гораздо чаще, чем на свету
(лампы, факелы, костёр, факел или фонарь в руке). Огонёк справа снизу показывает, на свету ли ты.

/horror trap fire - "Не моргай": найди костёр. Пока смотришь на Вендиго, он стоит;
отвернулся или моргнул - идёт к тебе. (/horror trap hide и light - другие две игры.)
