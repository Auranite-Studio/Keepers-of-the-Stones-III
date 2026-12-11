# Создание камня стихии с функционалом

Инструкция для Keepers of the Stones III: Minecraft 1.21.1, Java 21, NeoForge 21.1.215, Curios 9.5.1 и Abloom API beta.40. Пространство имён — `kots`, Java-пакет — `com.auranite.keepersofthestonesthree`.

Готовые примеры: [огонь](docs/fire-stone.md), [ветер](docs/wind-stone.md), [земля](docs/earth-stone.md), [вода](docs/water-stone.md). Общие правила проекта находятся в [AGENTS.MD](AGENTS.MD). Наличие текстуры или модели в ресурсах не означает, что предмет уже зарегистрирован и работает.

Ниже ледяной камень используется как пример новой реализации. Имена `IceBladeItem`, `IceStoneState` и другие имена с `Ice` обозначают предлагаемые классы. Перед созданием файлов проверьте, какие ресурсы и идентификаторы уже существуют. Числа и условия способности нужно выбрать по описанию новой стихии.

## 1. Сначала определите механику

До написания обработчиков зафиксируйте следующие параметры в `docs/ice-stone.md`:

| Часть | Что определить |
| --- | --- |
| Камень | ID предмета, название, условия активности. |
| Оружие | ID, базовый урон, скорость атаки, число стадий, стихия и RP каждого этапа. |
| Криты | Шанс и бонус критического урона, дополнительные бонусы камня. |
| Ресурс | Очки или стаки, начальное количество, условия получения, общий интервал, предел запаса. |
| Активная способность | Управление, цена, момент списания, длительность, перезарядка и условия отмены. |
| Урон | Формула, радиус, центр, проверка стен, сопротивления, криты и собственные RP способности. |
| Пассивные бонусы | Атрибуты, величины и условия окружения. |
| Жизненный цикл | Поведение при снятии камня, смене оружия, выходе, смерти, возрождении и смене измерения. |
| Интерфейс | Когда виден индикатор и как он показывает доступность, подготовку и перезарядку. |

Отдельно решите, даёт ли сама способность ресурс для следующего применения. Если нет, исключите её урон из начисления очков. Для переключаемой способности определите возврат ресурса при отмене и поведение повторного нажатия.

## 2. Подготовьте файлы

Пути в таблице указаны относительно `src/main/`.

| Файл или каталог | Назначение |
| --- | --- |
| `java/.../item/Kots3Items.java` | Регистрация камня, оружия и четырёх частей брони. |
| `java/.../item/Kots3Tabs.java` | Камень в творческой вкладке. |
| `java/.../item/IceBladeItem.java` | Характеристики оружия, ПКМ и удаление оружия без камня. |
| `java/.../item/IceArmorItem.java` | Материал, четыре части брони и очистка надетой брони без камня. |
| `java/.../event/ElementalStoneCuriosHandler.java` | Подключение комплекта к общему управлению экипировкой. |
| `java/.../ability/IceStoneState.java` | Состояние способности без зависимостей от Minecraft. |
| `java/.../event/IceStoneAbilityHandler.java` | Серверная логика способности, сохранение, события и синхронизация. |
| `java/.../network/SyncIceStatePayload.java` | Передача состояния с сервера клиенту, если нужен индикатор. |
| `java/.../client/IceStoneOverlay.java` | Отрисовка индикатора на клиенте. |
| `resources/data/kots/elemental_weapons/ice_blade.json` | Стадии оружия и параметры Abloom. |
| `resources/assets/kots/` | Модели, текстуры, переводы и значки интерфейса. |

Здесь `java/.../` означает `java/com/auranite/keepersofthestonesthree/`. Дополнительные эффекты и mixin-классы создавайте по необходимости механики.

## 3. Зарегистрируйте предметы

В [Kots3Items.java](src/main/java/com/auranite/keepersofthestonesthree/item/Kots3Items.java) объявите новые поля рядом с другими стихиями:

```java
public static final DeferredItem<Item> ICE_STONE;
public static final DeferredItem<Item> ICE_BLADE;
public static final DeferredItem<Item> ICE_ARMOR_HELMET;
public static final DeferredItem<Item> ICE_ARMOR_CHESTPLATE;
public static final DeferredItem<Item> ICE_ARMOR_LEGGINGS;
public static final DeferredItem<Item> ICE_ARMOR_BOOTS;
```

В существующем блоке `static` зарегистрируйте их после создания соответствующих классов:

```java
ICE_STONE = REGISTRY.register("ice_stone",
        () -> new ElementalStoneItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE), "ice", "ice_ability"));
ICE_BLADE = REGISTRY.register("ice_blade", IceBladeItem::new);
ICE_ARMOR_HELMET = REGISTRY.register("ice_armor_helmet", IceArmorItem.Helmet::new);
ICE_ARMOR_CHESTPLATE = REGISTRY.register("ice_armor_chestplate", IceArmorItem.Chestplate::new);
ICE_ARMOR_LEGGINGS = REGISTRY.register("ice_armor_leggings", IceArmorItem.Leggings::new);
ICE_ARMOR_BOOTS = REGISTRY.register("ice_armor_boots", IceArmorItem.Boots::new);
```

В `displayItems` файла [Kots3Tabs.java](src/main/java/com/auranite/keepersofthestonesthree/item/Kots3Tabs.java) добавьте `tabData.accept(Kots3Items.ICE_STONE.get());`. Связанное оружие и броню игрок получает через камень; отдельно добавлять их во вкладку нужно только при таком требовании.

Не переименовывайте существующие ID: они используются в сохранениях, моделях, тегах и данных оружия.

`ElementalStoneItem` добавляет камню три раздела подсказки: пассивный навык, дополнительную способность и активную способность. Полное описание раскрывается при удержании Shift; без него показано приглашение раскрыть текст. Для примера выше нужны переводы `tooltip.kots.ice_stone_passive`, `tooltip.kots.ice_stone_environment`, `tooltip.kots.ice_stone_ability` и название `ability.kots.ice_ability`; замените последнее на выбранный ID способности. Общие заголовки и приглашение удерживать Shift уже переведены. Описания и подсказки способностей добавляйте только камням.

## 4. Подключите Curios и выдачу комплекта

Добавьте `"kots:ice_stone"` в массив `values` обоих файлов, сохранив остальные камни и `"replace": false`:

- [data/curios/tags/item/stone.json](src/main/resources/data/curios/tags/item/stone.json) — тег `curios:stone`, разрешающий камень в слоте.
- [data/kots/curios/tags/item/stone.json](src/main/resources/data/kots/curios/tags/item/stone.json) — дополнительный список камней в ресурсах проекта.

Общий слот `stone` уже назначен игроку в `data/kots/curios/entities/` и настроен в `data/kots/curios/slots/`. Для очередной стихии используйте этот слот.

В перечисление `StoneSet` файла [ElementalStoneCuriosHandler.java](src/main/java/com/auranite/keepersofthestonesthree/event/ElementalStoneCuriosHandler.java) добавьте запись, заменив завершающую точку с запятой предыдущей записи запятой:

```java
ICE("Kots3IceSetGranted", "Kots3IceOriginalArmor", Kots3Items.ICE_STONE, Kots3Items.ICE_BLADE,
        Kots3Items.ICE_ARMOR_HELMET, Kots3Items.ICE_ARMOR_CHESTPLATE,
        Kots3Items.ICE_ARMOR_LEGGINGS, Kots3Items.ICE_ARMOR_BOOTS);
```

Добавьте публичные методы `hasIceSetGranted(ServerPlayer)` и `hasIceStoneEquipped(ServerPlayer)` по образцу земли. Первый читает флаг выдачи комплекта; второй проверяет реальный камень в Curios. Активность способности должна опираться на наличие камня у живого игрока вне режима наблюдателя.

Добавьте оружие в `isBoundWeapon`. Общие обработчики выбрасывания, рамок и стоек, а также [SlotMixin.java](src/main/java/com/auranite/keepersofthestonesthree/mixin/SlotMixin.java) используют этот метод.

Запись в `StoneSet` подключает сохранение прежней брони, выдачу нового комплекта, снятие вещей, обработку дропа и клонирование. Сохраните два прохода смены стихий: сначала снять старый комплект и восстановить броню, затем выдать новый. Иначе броня прежней стихии может сохраниться как исходная.

## 5. Создайте оружие и броню

Для оружия используйте [EarthHammerItem.java](src/main/java/com/auranite/keepersofthestonesthree/item/EarthHammerItem.java) или [AirRapierItem.java](src/main/java/com/auranite/keepersofthestonesthree/item/AirRapierItem.java) как пример структуры:

1. Задайте характеристики через `SwordItem.createAttributes` и отдельную константу базового урона для формул способности.
2. Если оружие не должно ломаться, удалите `DataComponents.MAX_DAMAGE` через `ModifyDefaultComponentsEvent`.
3. В `use` разрешите нужную руку и вызовите серверный обработчик способности. Клиент предсказывает использование, сервер проверяет камень, ресурс и перезарядку.
4. Для переключения по ПКМ учитывайте удержание кнопки. Minecraft повторяет обычное использование каждые четыре тика. Пример молота использует `startUsingItem`, длительность использования и проверку `isUsingItem`, чтобы отпускание и новое нажатие отличались от удержания. Отпускание само по себе не должно отменять подготовленный режим.
5. Описание способности добавьте камню через переводы `ElementalStoneItem`; подсказку оружия оставьте стандартной.
6. В `inventoryTick` удаляйте оружие без флага комплекта и соответствующего камня. Учитывайте обе руки.

Для брони используйте [EarthArmorItem.java](src/main/java/com/auranite/keepersofthestonesthree/item/EarthArmorItem.java): зарегистрируйте материал `kots:ice_armor`, задайте защиту и прочность, создайте вложенные классы `Helmet`, `Chestplate`, `Leggings`, `Boots`. В `inventoryTick` очищайте только надетую часть без камня и флага комплекта. Броня в обычных слотах инвентаря не должна исчезать из-за проверки надетого комплекта.

Общие обработчики уже накладывают на выдаваемое снаряжение проклятия привязки и утраты.

## 6. Опишите стадии оружия в Abloom

Создайте `src/main/resources/data/kots/elemental_weapons/ice_blade.json`. Пример формата с четырьмя стадиями; значения нужно согласовать с механикой новой стихии:

```json
{
  "item": "kots:ice_blade",
  "base_element": "ICE",
  "crit_chance": 0.24,
  "crit_damage": 1.5,
  "stages": {
    "1": { "element": "PHYSICAL", "accumulation_multiplier": 1.0, "damage_multiplier": 0.6 },
    "2": { "element": "PHYSICAL", "accumulation_multiplier": 3.0, "damage_multiplier": 0.8 },
    "3": { "element": "ICE", "accumulation_multiplier": 3.0, "damage_multiplier": 1.0 },
    "4": { "element": "ICE", "accumulation_multiplier": 7.0, "damage_multiplier": 1.2 }
  }
}
```

`item` должен совпадать с регистрацией оружия. `crit_chance: 0.24` означает 24%; `crit_damage: 1.5` задаёт дополнительный критический бонус 150%. `damage_multiplier` умножает входящий урон стадии. Несмотря на название, `accumulation_multiplier` в текущих файлах используется как значение накопления RP до модификаторов Abloom.

Abloom ведёт стадии отдельно для каждой пары атакующего и цели и сбрасывает комбинацию после паузы. Если способность связана с конкретной стадией, читайте фактическую стадию Abloom. Отдельный счётчик кликов будет расходиться с попаданиями, сменой цели и сбросами комбинации.

## 7. Разделите состояние и серверную логику

В `ability/IceStoneState.java` храните очки, сроки перезарядки и подготовку. Этот класс должен содержать правила переходов без `Player`, мира, сети и Minecraft NBT. Примеры: [EarthStoneState.java](src/main/java/com/auranite/keepersofthestonesthree/ability/EarthStoneState.java) и [FireStoneState.java](src/main/java/com/auranite/keepersofthestonesthree/ability/FireStoneState.java).

В `event/IceStoneAbilityHandler.java` реализуйте:

- Проверку живого `ServerPlayer`, режима наблюдателя и камня в Curios.
- Начисление ресурса по подтверждённым событиям, оплату способности и её серверное выполнение.
- Хранение состояния по UUID, сохранение в отдельный ключ `Kots3IceState` и восстановление после входа.
- Временные модификаторы атрибутов с уникальными ID `kots:ice_stone_*`.
- События входа, выхода, смерти, клонирования, смены измерения и остановки сервера.
- Синхронизацию только изменившихся данных и очистку серверных кешей.

Сроки считайте в тиках общего серверного времени, как в существующих обработчиках: `player.server.overworld().getGameTime()`. Одна секунда — 20 тиков. Для прибавки 20% к процентному атрибуту Abloom используйте `0.20`; учитывайте назначение самого атрибута и выбранную операцию модификатора.

Обработчик подключите один раз в конструкторе [KeepersOfTheStonesIIIMod.java](src/main/java/com/auranite/keepersofthestonesthree/KeepersOfTheStonesIIIMod.java):

```java
NeoForge.EVENT_BUS.register(new IceStoneAbilityHandler());
```

Регистрацию предметов, эффектов, сетевых сообщений и клиентских слоёв выполняйте через шину мода по существующим примерам. Не регистрируйте один обработчик одновременно вручную и через автоматическую подписку.

## 8. Подключите урон, криты и резонанс

Для отдельного урона способности используйте публичный API Abloom:

```java
ElementDamageHandler.dealElementDamage(target, ElementType.ICE,
        baseDamage * abilityMultiplier, 0.0F, player, false);
```

Это фрагмент внутри обработчика: `target`, `baseDamage`, `abilityMultiplier` и `player` должны быть определены вашей механикой. Нулевое накопление передавайте, когда способность не должна добавлять собственные RP.

Для урона по области проверьте радиус, высоту, стены по требованиям, союзников, собственных питомцев, попутчиков и разрешение PvP. Уточните, должен ли отдельный удар способности проходить сразу после обычного попадания: тики неуязвимости могут поглотить такой урон. Землетрясение временно сбрасывает их для своего отдельного удара и восстанавливает значение в `finally`.

Если ресурс зависит от критического попадания, используйте фактический результат Abloom и подтверждённый положительный урон в `LivingDamageEvent.Post`. Критический бросок до отменённого или нулевого урона не подтверждает успешное попадание.

В Abloom beta.40 нет публичного события резонанса. Существующие mixin-классы огня, ветра, земли и воды показывают подключение к обычному и разбитому путям резонанса. Если нужны такие подключения, добавьте новый класс в `mixin/` и [kots.mixins.json](src/main/resources/kots.mixins.json). У внутренних классов Abloom используется `remap = false`; при обновлении зависимости перепроверьте сигнатуры.

У прямого API beta.40 есть особенность чтения сопротивления атакующего. Существующие `FlameTongueResistanceMixin`, `WindGustResistanceMixin` и `EarthquakeResistanceMixin` исправляют расчёт только внутри контекста соответствующей способности. Для новой стихии проверьте сопротивление цели и ограничьте аналогичную поправку собственной способностью. Контексты вложенного урона всегда восстанавливайте в `finally`.

Проверяйте здоровье цели и отображение цифр отдельно. Abloom ограничивает показ цифр на одной цели интервалом в пять тиков: отдельная способность сразу после оружия может нанести урон, но её число будет скрыто. При необходимости обходите ограничение только для своего дополнительного урона, сохраняя цвет стихии, сопротивление и отметки критов.

## 9. Добавьте ресурсы и переводы

Все пути ниже относятся к `src/main/resources/assets/kots/`.

| Ресурс | Пример пути |
| --- | --- |
| Модель камня | `models/item/ice_stone.json` |
| Текстура камня | `textures/item/ice_stone.png` |
| Модель оружия | `models/item/ice_blade.json`, при объёмной геометрии также `models/custom/ice_blade.json` |
| Текстуры оружия | Пути, на которые ссылается его модель. |
| Модели предметов брони | `models/item/ice_armor_helmet.json` и остальные три части. |
| Значки предметов брони | `textures/item/ice_armor_helmet.png` и остальные части. |
| Надетая броня | `textures/models/armor/ice_armor_layer_1.png` и `ice_armor_layer_2.png` для слоя `kots:ice_armor`. |
| Индикатор | Прозрачные PNG в `textures/gui/`. |
| Переводы | `lang/ru_ru.json` и `lang/en_us.json`. |

Для обычного плоского предмета допустим родитель `minecraft:item/generated`. Объёмная модель с собственной геометрией должна сохранять свою структуру: родитель `item/generated` или `item/handheld` может превратить модель без `layer0` в невидимую.

Добавьте названия всех шести предметов в обе локализации, например `item.kots.ice_stone` и `item.kots.ice_blade`, а также все используемые ключи подсказок и эффектов. Для специального эффекта дополнительно зарегистрируйте его в `Kots3Effects`, добавьте класс эффекта и необходимые клиентские ресурсы.

## 10. Синхронизируйте индикатор

Если нужен интерфейс, создайте `SyncIceStatePayload` по образцу [SyncCrushingPayload.java](src/main/java/com/auranite/keepersofthestonesthree/network/SyncCrushingPayload.java). Используйте собственный ID `kots:sync_ice_state`, согласованный порядок записи и чтения полей и клиентские ключи `Kots3ClientIce*`.

Зарегистрируйте пакет через `registrar.playToClient(...)` в `registerNetworking`. В обработчике обновляйте клиентские данные через `context.enqueueWork`. Клиентская копия нужна для отображения; очки и разрешение способности определяет сервер.

Клиентский слой вынесите в `client/IceStoneOverlay.java` с ограничением `Dist.CLIENT` и регистрацией через `RegisterGuiLayersEvent`. За основу можно взять [CrushingOverlay.java](src/main/java/com/auranite/keepersofthestonesthree/client/CrushingOverlay.java). Учитывайте скрытый интерфейс, смерть, режим наблюдателя, наличие оружия и активного камня.

Прозрачность должна быть в PNG. Для индикатора по образцу земли используйте отдельные серое, цветное и подготовленное состояния без фона, текста и чисел. Число стаков и сообщения над хотбаром добавляйте только при соответствующем требовании к новой стихии.

## 11. Проверьте реализацию

Для правил очков, оплаты, отмены и таймеров добавьте проверки в `src/test/java/com/auranite/keepersofthestonesthree/ability/IceStoneStateTest.java`. Игровые проверки разместите в `src/gameTest/java/com/auranite/keepersofthestonesthree/IceStoneGameTests.java`, используя существующие примеры и шаблон `kots:empty`.

Минимальные сценарии:

1. Камень помещается в Curios, комплект выдаётся один раз, старая броня возвращается при снятии и смене стихии.
2. Стадии, RP, криты, оба нужных пути резонанса и модификаторы соответствуют описанию.
3. Цена, перезарядка, удержание ПКМ, повторное нажатие и возврат ресурса работают без дублирования.
4. Обычные `ServerPlayer.attack(...)` с паузами между заряженными ударами запускают способность. Только прямой `target.hurt(...)` не покрывает обычный бой.
5. Здоровье основной и соседних целей уменьшается по формуле; сопротивления, отмена урона, союзники, радиус и повторный урон учитываются.
6. Выход, повторный вход, смена измерения, смерть и клонирование сохраняют или очищают данные по принятому правилу; проверьте оба значения `keepInventory`.
7. Оружие нельзя выбросить или передать в контейнер, рамку и стойку; предметы без камня очищаются.
8. В клиенте видны модели, броня, состояния индикатора, числа отдельного урона, частицы, звук и обе локализации.

Из корня репозитория выполните:

```powershell
& 'C:\Program Files\Java\jdk-21\bin\java.exe' -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain build runGameTestServer
```

Скриптов `gradlew` и `gradlew.bat` в репозитории нет. `build` компилирует игровые проверки, но запускает только JUnit; для выполнения GameTest нужен `runGameTestServer`.

Результаты: JAR в `build/libs/`, JUnit в `build/reports/tests/test/`, игровой журнал в `build/gameTestRun/logs/latest.log`. Клиент запускается той же командой wrapper с задачей `runClient`. Сборка и серверные проверки не заменяют проверку отрисовки и управления в клиенте.

После реализации обновите описание новой стихии в `docs/` и перечень реализованных механик в `AGENTS.MD`. Готовый камень должен иметь согласованные регистрацию, экипировку, боевое состояние, ресурсы, интерфейс и подтверждённое поведение в игре.
