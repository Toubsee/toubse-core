# ToubseCore v4 - Paper 26.3

## WICHTIG
- Minecraft 26.3
- Paper 26.3 (Build 175+ stable)
- Java 25 MUSS installiert sein! (java -version -> 25)
- api-version: 26.3 in plugin.yml
- paper-api: 26.3-R0.1-SNAPSHOT in pom.xml

## Bauen
JDK 25 installieren, dann:
mvn package
-> target/ToubseCore-4.0.0-26.3.jar in plugins/

## Aenderungen zu 1.21
- setItemModel (deprecated) -> DataComponentTypes.ITEM_MODEL (26.3 stable Data Component API)
- Java 21 -> Java 25
- Alte 1.21 Jar laeuft NICHT auf 26.3 Servern!

## Commands
/menu, /rang, /perks, /shop, /daily, /spawn, /setspawn, /taler, /pay, /setrank, /team, /claim, /home, /sethome, /tpa, /warp
