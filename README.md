# Board Meeting Mobile

Version **application** de [Board Meeting](https://github.com/Njko/board_meeting) : les mêmes jeux de société classiques entre amis, réimplémentés en **Kotlin Multiplateforme** et **Compose Multiplatform** pour profiter des plateformes (Android, iOS, Windows, Linux, macOS) au lieu des contraintes d'une page web statique.

Première cible : **Android**. Le site reste la porte d'entrée sans installation ; l'application vise ceux qui veulent un client plus soigné.

## État

| | Android | Ordinateur (Windows, Linux, macOS) | iOS |
| --- | --- | --- | --- |
| Projet et compilation | ✓ | ✓ | framework partagé ✓, projet Xcode à venir |
| Touché-coulé : règles, empreinte | ✓ (code commun) | ✓ | ✓ |
| Touché-coulé : placement de la flotte | ✓ | ✓ | — |
| Partie à deux (liaison entre appareils) | à venir | à venir | à venir |

Le suivi des jeux et fonctions du site est dans [docs/suivi-board-meeting.md](docs/suivi-board-meeting.md).

## Structure

| Module | Rôle |
| --- | --- |
| `shared/` | Bibliothèque Kotlin Multiplateforme : règles des jeux (code pur, testé), écrans Compose communs. Cibles Android, JVM (`desktop`), iOS (`iosArm64`, `iosSimulatorArm64`) |
| `androidApp/` | Application Android (`MainActivity` → `App()`) |
| `desktopApp/` | Application ordinateur (fenêtre Compose → `App()`), paquets `.dmg`, `.msi`, `.deb` |
| `iosApp/` | À venir : projet Xcode qui appelle `MainViewController()` du framework `Shared` |

## Développer

JDK 17 ou plus récent ; pour Android, le SDK Android (Android Studio s'en charge).

```bash
./gradlew :shared:desktopTest           # tests du code commun (rapides, sans émulateur)
./gradlew :androidApp:installDebug      # installer sur un téléphone ou un émulateur branché
./gradlew :desktopApp:run               # lancer la version ordinateur
./gradlew :desktopApp:packageDistributionForCurrentOS   # paquet .dmg / .msi / .deb
./gradlew :shared:iosSimulatorArm64Test # tests sur simulateur iOS (macOS uniquement)
```

Chaque push lance la [construction GitHub Actions](.github/workflows/build.yml) : tests, APK de debug (téléchargeable dans les artefacts du workflow), application ordinateur, et framework iOS sur macOS.

Consignes de code : [AGENTS.md](AGENTS.md).
