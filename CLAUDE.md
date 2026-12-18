# HytaleLSGmod — guía para agentes de IA

Mod de Hytale (Java 25, plugin de servidor) que conecta el juego con **LifeSync-Games (LSG)**: el jugador
gana puntos con actividades de la vida real y los canjea por items dentro del juego.

## Regla principal

**Cada recompensa del mod existe en DOS lugares y ambos deben quedar sincronizados:**

1. **El mod**: `LsgRewardCatalog` + assets del item (lo que se entrega en el juego).
2. **La base de datos de LSG**: una *mecánica* del videojuego Hytale (lo que LSG Client muestra en el panel F3
   y lo que descuenta los puntos).

Si agregas, cambias o quitas una recompensa/item/mecánica y solo tocas el código, **la tarea no está
terminada**: hay que actualizar también la base de datos (ver checklist abajo) y decírselo al usuario.

> Peligro: LSG Client **descuenta los puntos ANTES** de avisar al juego. Una mecánica en la BD sin su
> `reward_id` en el mod hace que el jugador pierda los puntos (el adaptador responde 422 `unknown_reward`).
> Nunca dejes mecánicas en la BD que el mod no sepa entregar.

## Arquitectura

```
Panel del mod (Estatua LifeSync)          LSG Client (app Electron, panel F3)
  |  login usuario/contraseña                |  sesión propia de la app
  v                                          v
AuthUrl/CoreApiUrl (prod por defecto)    API local de la app http://localhost:3333 (auth + core)
                                             |  1) POST /videogames/{id}/players/{pid}/redeem  (descuenta)
                                             |  2) POST http://localhost:7878/reward {reward_id} (avisa al mod)
                                             v
                                   LsgRewardAdapter (dentro del mod) -> entrega el item
```

- **Puntos por dimensión**: cada recompensa pertenece a una `LsgDimension` y **solo se paga con puntos de
  esa dimensión**, tanto en el panel del mod como en LSG Client (la mecánica lleva `attribute_id`).
  El panel del mod (`LsgMainPage` -> `LsgApiClient.redeemReward`) usa el **mismo endpoint que LSG Client**:
  busca el juego `AppVideogameName`, la mecánica con `options.reward_id` y hace
  `POST /videogames/{id}/players/{pid}/redeem` (permitido al rol player). Si la mecánica no existe en la BD,
  falla sin descontar. **No usar** `POST /players/{id}/points/adjust`: es solo admin/researcher/developer. Los saldos negativos cuentan como 0. El mod **no tiene
  niveles** (se quitaron para alinearse con LSG Client); la cabecera muestra el saldo de cada dimensión.
- **UI del catálogo** (`LsgMain.ui` + `LsgRewardCard.ui`): grilla con scroll (`TopScrolling` > `LeftWrap`) y filtro
  por dimensión. Una recompensa nueva aparece sola en la grilla y en su filtro: no hay que tocar los `.ui`.
  Mantener las fichas con poco texto (icono, nombre, costo, estado); descripción y efectos van al panel de detalle.
- **Login doble** (`ui/LsgLoginPage.java`, `Common/UI/Custom/Pages/LsgLogin.ui`):
  - Opción 1 "Conectar con LSG Client": usa `/whoami` de la app (sin contraseña). Modo `LsgConnectionMode.APP`.
  - Opción 2 "Iniciar Sesion": login directo contra los servicios del mod. Modo `MOD`.
  - **Vínculo automático** (`session/LsgAutoLink.java`, config `AutoLinkLsgClient`): al entrar al mundo
    (`PlayerReadyEvent`) y al abrir la Estatua sin sesión, si LSG Client tiene sesión el jugador queda en modo APP.
    Solo un jugador vinculado a la vez (la app tiene una sola sesión). `/lsg logout` lo desactiva hasta reentrar.
    Para probar el login de la opción 2 con LSG Client abierto: `/lsg logout` antes de usar la Estatua.
- La API local de la app (3333) tiene **una sola sesión**: ignora `Authorization` y usa la de la app.
  `POST /login` en 3333 reemplaza la sesión de la app.
- **Adaptador** `app/LsgRewardAdapter.java`: puerto **7878 fijo** (está hardcodeado en LSG Client), solo loopback.
  Contrato estricto (la app valida con `additionalProperties: false`):
  - `GET /health` -> `{"status":"ok","game_ready":bool}` (true si hay un jugador vinculado en modo APP)
  - `POST /reward` `{"reward_id":N}` -> `200 {"ok":true}` | `400` | `422 unknown_reward` | `503 game_not_ready` | `504 application_timeout`
  - Contrato oficial: `GET http://localhost:3333/contracts/game-adapter/openapi.json`
- Cambios de UI/página (`close()`, abrir páginas, dar items) deben ejecutarse en el **hilo del mundo**
  (`world.execute(...)`); los callbacks HTTP corren en el pool común y Hytale lanza `Assert not in thread!`.

## Checklist: agregar una recompensa nueva

1. **Assets del item** (si es un item nuevo):
   - `src/main/resources/Server/Item/Items/<Carpeta>/<ItemId>.json`
   - Modelo/textura en `src/main/resources/Common/Items/...` (`.blockymodel` + `.png`)
   - Icono `src/main/resources/Common/Icons/ItemsGenerated/<ItemId>.png`
   - Efectos (si aplica) en `src/main/resources/Server/Entity/Effects/...`
   - Interacciones Java nuevas se registran en `LsgPlugin.setup()` (ver `LsgBlessedJumpInteraction`).
2. **Catálogo** `src/main/java/dev/hytalemodding/rewards/LsgRewardCatalog.java` — nuevo `LsgReward(...)`:
   - `itemId`: ID exacto del item de Hytale.
   - `name`, textos: **sin tildes ni ñ** (la fuente de la UI de Hytale y del overlay no las muestra).
     El `name` es además la clave de la mecánica en la BD (ver abajo).
   - `cost`: puntos **de `dimension`** que cuesta (mismo valor que `options.cost_amount` en la BD).
   - `rewardId`: entero **único y estable**. Es lo que LSG Client envía al adaptador.
     Usa el siguiente número libre; **nunca reutilices ni cambies** uno ya registrado en alguna BD.
   - `dimension`: `LsgDimension` cuyos puntos se descuentan en el mod y en LSG Client
     (SOCIAL=1, FISICA=2, AFECTIVA=3, MENTAL=4; es el `options.attribute_id` de la mecánica).
   - `mechanicType`: uno de `buff`, `nerf`, `speed`, `health`, `economy`, `modifier` (otro valor = error en el core).
3. **Compilar**: `./gradlew build` -> `build/libs/LifeSync-Games-Mod-<version>.jar` (copiar a la carpeta de mods de Hytale).
   Subir `version` en `gradle.properties`, correr `./gradlew updatePluginManifest` y anotar el cambio en `CHANGELOG.md`.
   Correr `./gradlew exportMechanics` y commitear `docs/admin/hytale-mechanics.json` (lo usa el admin con
   `scripts/register-mechanics.ps1`; guía en `docs/admin/REGISTRAR_MECANICAS.md`).
4. **Registrar en la BD** (en cada ambiente que se use; ver "Ambientes"):
   - En el juego, con LSG Client logeado (rol admin, researcher o developer): `/lsg sync`.
   - Hace `GET /videogames?refresh=true`, crea el juego "Hytale" con `HytaleClient.exe` si no existe,
     y `POST /videogames/{id}/mechanics/bulk` con `options = {reward_id, attribute_id, cost_amount, item_id}`.
5. **Verificar**:
   ```bash
   curl -s http://localhost:3333/videogames/<ID_HYTALE>/mechanics
   ```
   Cada mecánica debe tener `options.reward_id`, `options.attribute_id` y `options.cost_amount`
   (sin ellos el botón "Redeem" de la app sale como "Unavailable").
6. Abrir F3 en el juego. Si Hytale estaba abierto cuando se creó el juego en la BD, **reiniciar Hytale**
   (la app no recarga el ID del juego mientras está corriendo).

## Checklist: modificar o quitar una recompensa

- `/lsg sync` **NO actualiza** mecánicas que ya existen (las reporta como "ya existia"): no cambia
  `options`, descripción ni tipo. Para cambiar costo, dimensión o `reward_id` de una existente:
  - `PUT /admin/modifiable-mechanics-videogames/{mmvId}` (vía `http://localhost:3333`) con las nuevas `options`, o
  - LSG Client -> Admin, o
  - borrar el vínculo (`DELETE /admin/modifiable-mechanics-videogames/{mmvId}`) y volver a correr `/lsg sync`.
- **Renombrar** una recompensa crea una mecánica nueva en el catálogo global (`modifiable_mechanic.name` es la
  clave); el vínculo viejo queda en el juego y hay que borrarlo.
- **Quitar** una recompensa: borrarla de `LsgRewardCatalog` **y** borrar su vínculo en la BD de cada ambiente
  (si no, la app la sigue ofreciendo y el jugador pierde puntos al canjearla).
- Siempre avisar al usuario qué cambios de BD quedaron pendientes en ambientes donde el agente no tiene acceso.

## Ambientes de LSG

| Ambiente | Cómo se elige | Hytale | Quién puede registrar mecánicas |
|---|---|---|---|
| Local Docker | Login de LSG Client -> "Local Docker" (`%APPDATA%\LSG Client\connection-profile.json` = `local`) | ID 26 — recompensas 1–8 registradas (2026-10-21). Armaduras 5–8 renombradas en el lugar a "… del Juramento" / `Armor_Oathsworn_*` (2026-11-07, `PUT` de mecánicas 35–38 y vínculos 38–41) | El usuario (cuenta `developer`) con `/lsg sync` |
| Producción `https://core.lifesyncgames.info` (`/lsg-auth`, `/lsg-core-api`; migrado desde `lsg.diinf.usach.cl` el 2026-12-18) — **default del mod** | Login -> "Remote API" | ID 75 — recompensas 1–8 registradas con `/lsg sync` (2026-12-01, vínculos mmv 219–226) | El usuario (cuenta con roles `player, researcher`) con `/lsg sync` o `scripts/register-mechanics.ps1 -UseLsgClient` |

- Cada ambiente tiene su propia BD: hay que sincronizar en ambos.
- Contenedores locales: `lsg_db` (MySQL, BD `db_lsg`), `lsg_auth` (8001), `lsg_core_api` (8012).
  Errores 5xx del core aparecen en LSG Client como "Core backend is unavailable": revisar `docker logs lsg_core_api`.
- La BD local **no traía la columna `videogame.executable`** (el dump de `lsg-core-api-prod/db/init` está
  desactualizado respecto del changelog v1.2.3.2). Se agregó a mano el 2026-10-20:
  `ALTER TABLE videogame ADD COLUMN executable VARCHAR(255) NULL AFTER type;`
  Si se recrea el volumen de MySQL hay que volver a aplicarla.
- En la BD local el atributo Linguistico (5) no tiene `point_dimension`: no acumula puntos.
- Código del core para consultar endpoints/roles: repo `lsg-core-api-prod`, carpeta `app/api/` (`games.py`, `points.py`, `admin_config.py`).

## Herramientas de prueba

- `scripts/add-test-points.ps1`: suma puntos de prueba (por defecto +500 en Social, Fisico, Afectivo y Mental)
  al jugador logeado en LSG Client. Solo corre si la app está en Local Docker.
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\scripts\add-test-points.ps1
  powershell -ExecutionPolicy Bypass -File .\scripts\add-test-points.ps1 -Amount 500 -Direction DEBIT
  ```
- Cuenta local **sin privilegios** (solo rol `player`, id 65): `jugador.prueba@lsg.local`. La contraseña está en
  `.local/usuarios-prueba.md` (ignorado por git; no copiarla a archivos versionados). Darle puntos:
  `add-test-points.ps1 -PlayerId 65` con LSG Client en Local Docker y la cuenta developer.
- `/lsg status`: estado de auth/core, LSG Client, adaptador 7878 y modo de sesión del jugador.
- Probar el adaptador sin el juego: `curl http://localhost:7878/health`.

## Configuración (`lsg_config`)

`AuthUrl` / `CoreApiUrl` (login del mod; producción por defecto, Docker local = `http://localhost:8001` / `8012`),
`AppApiUrl` (LSG Client, `http://localhost:3333`), `AppVideogameName` (`Hytale`), `EnableRewardAdapter` (`true`).
El archivo vive en la carpeta de datos del mod (`LifeSyncGames_LifeSyncGamesMod`); una config ya guardada
no toma los nuevos defaults: hay que editarla o borrarla.

## Publicación (CurseForge)

- Identidad del manifest: `LifeSyncGames:LifeSyncGamesMod` (`manifest_group` / `mod_id` en `gradle.properties`).
  **No cambiarla**: cambia la carpeta de datos y los usuarios pierden config y perfiles.
- Textos, logo 400x400 y checklist: `docs/curseforge/`. Cada archivo subido necesita changelog (`CHANGELOG.md`).
- Ajustes de máquina (`org.gradle.java.home`, `hytaleHomeOverride`) van en `~/.gradle/gradle.properties`, nunca en el repo.
- Servidor objetivo: **release 0.8.1** (`patchline = release`, `hytale_version = 0.8.1` fijo). La API cambia entre
  release y pre-release (p. ej. `HytaleServer.getTaskScheduler()` no existe en release): compilar contra la versión
  a publicar. Un mundo creado en pre-release no abre en release ("Version 5 is newer than expected version 4").
- `src/main/resources/lsg_config.json` debe quedar con las URLs de producción al commitear (JSON sin comentarios).
- No loguear cuerpos de respuesta de login ni datos de usuario (el body trae el `access_token`).
