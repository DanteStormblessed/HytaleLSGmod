# LifeSync-Games Mod

<img src="docs/curseforge/logo-400.png" alt="LifeSync-Games" width="160" align="right">

Mod de Hytale (plugin de servidor en Java 25) que conecta el juego con **LifeSync-Games (LSG)**:
el jugador gana puntos con actividades de la vida real (ejercicio, estudio, vida social…) y los canjea
por items dentro de Hytale.

Proyecto del [Interaction Lab](https://interaction-lab.cl/).

## Funcionalidades

- **Estatua de LifeSync**: bloque que se fabrica en la Mesa de trabajo (Tinkering, 5 Rubble Stone).
  Al interactuar con ella (F) se abre el panel de LifeSync-Games.
- **Dos formas de iniciar sesión**: vincularse con la app de escritorio **LSG Client** (sin contraseña)
  o iniciar sesión con una cuenta de LifeSync-Games.
- **Catálogo de 8 recompensas**, cada una pagada con puntos de una dimensión (Social, Física, Afectiva, Mental):
  pociones de Super Regeneración (Vida, Maná, Stamina), Arándanos Benditos y la Armadura del Juramento.
- **Canje desde el overlay F3 de LSG Client**: la app avisa al mod por `http://localhost:7878` y el item se entrega en el juego.
- **Perfil** con saldo por dimensión e historial de canjes.

Comandos: `/lsg gui`, `/lsg login`, `/lsg logout`, `/lsg status`, `/lsg sync` (solo cuentas admin/researcher/developer).

## Servicios y configuración

Por defecto el mod usa los servidores oficiales de LifeSync-Games. Se configura en `lsg_config.json`
(carpeta de datos del mod en el servidor):

| Clave | Por defecto | Uso |
|---|---|---|
| `AuthUrl` | `https://core.lifesyncgames.info/lsg-auth` | Autenticación |
| `CoreApiUrl` | `https://core.lifesyncgames.info/lsg-core-api` | Puntos y canjes |
| `AppApiUrl` | `http://localhost:3333` | API local de LSG Client |
| `AppVideogameName` | `Hytale` | Nombre del juego registrado en LSG |
| `EnableRewardAdapter` | `true` | Recibir canjes del overlay F3 (puerto 7878, solo loopback) |
| `AutoLinkLsgClient` | `true` | Vincular solo al jugador con la sesion abierta en LSG Client (al entrar y al usar la Estatua). Apagar en servidores con varios jugadores |
| `EnableWelcomeMessage` | `true` | Mensaje de bienvenida |

Para desarrollo con el backend en Docker local: `AuthUrl = http://localhost:8001`, `CoreApiUrl = http://localhost:8012`.

## Compilar

Requiere Java 25.

```bash
./gradlew build
```

El jar queda en `build/libs/LifeSync-Games-Mod-<version>.jar`.

Los ajustes propios de cada máquina van en `~/.gradle/gradle.properties` (no en el repo), por ejemplo:

```properties
org.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-25...
hytaleHomeOverride=C:/ruta/a/Hytale/.../Assets.zip
```

Otros comandos útiles del [Hytale Gradle Plugin](https://github.com/AzureDoom/Hytale-Gradle-Plugin):
`./gradlew setupHytaleDev`, `./gradlew runServer`, `./gradlew updatePluginManifest`
(regenera `src/main/resources/manifest.json` desde `gradle.properties`).

## Publicación

Textos, logo y checklist para CurseForge en [`docs/curseforge/`](docs/curseforge/description.md).
Historial de versiones en [`CHANGELOG.md`](CHANGELOG.md).

## Licencia

[MIT](LICENSE).
