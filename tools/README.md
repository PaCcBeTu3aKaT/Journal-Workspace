# Ресурсы Орбиты

Запускайте команды из корня репозитория с JDK 27. Дополнительные библиотеки не нужны.
Генераторы пишут в `build/assets`. Обычная сборка Gradle берёт готовые файлы из репозитория.

```sh
java tools/BrandAssets.java
java tools/NoteMarkerFont.java
java tools/IconPacks.java
java tools/VerifyAssets.java
```

- BrandAssets читает classic.svg и sovietwave.svg из ресурсов приложения. Монохромные SVG хранятся как отдельные оригиналы. Java2D может сглаживать края иначе, поэтому перед заменой PNG и ICO проверьте их визуально.
- NoteMarkerFont создаёт шрифт для двух состояний пункта списка. Геометрия основана на Lucide. Лицензия находится в src/main/resources/workspace/iconpacks/LUCIDE-LICENSE.txt.
- IconPacks упаковывает собственные значки из sovietwave.tsv. Чтобы также пересобрать внешние коллекции, передайте пути к исходным ZIP при запуске, например `java tools/IconPacks.java lucide-main.zip phosphor.zip`. Поддерживаются пути lucide-main/icons/*.svg и SVGs/стиль/*.svg. В архиве должна быть лицензия. Если в Lucide отсутствует bold, генератор добавляет его из lucide-extra.tsv.
- VerifyAssets сверяет шрифт, распакованные каталоги и лицензии с ресурсами проекта. Проверяет размеры PNG, прозрачность углов и содержимое каждого кадра ICO. Учитывает все ранее созданные каталоги в build/assets/iconpacks. Для проверки с чистого листа сначала выполните задачу Gradle clean.

Учебный файл example.py в src/test/resources/workspace/examples копируется в демонстрационный проект. Для сборки Орбиты и генерации ресурсов интерпретатор Python не нужен.
