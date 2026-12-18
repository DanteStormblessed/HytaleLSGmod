# Registrar las recompensas del LifeSync-Games Mod en la base de datos

Guía para un **admin de LifeSync-Games**. Hay que hacerlo **una vez por ambiente**, y de nuevo cada vez
que el mod agregue recompensas.

## Por qué hace falta

Cada recompensa del mod es una *mecánica* del videojuego **Hytale** en la BD de LifeSync-Games. Sin esas
mecánicas no se puede canjear nada, ni desde el panel dentro del juego ni desde el overlay F3 de LSG Client.

Cada mecánica necesita en `options` estos campos:

| Campo | Significado |
|---|---|
| `reward_id` | ID que el mod reconoce para entregar el item. **No se puede cambiar.** |
| `attribute_id` | Dimensión que se descuenta (1 Social, 2 Física, 3 Afectiva, 4 Mental) |
| `cost_amount` | Costo en puntos |
| `item_id` | Item de Hytale (informativo) |

Las 8 mecánicas actuales están en [`hytale-mechanics.json`](hytale-mechanics.json). Ese archivo se genera
desde el código del mod con `./gradlew exportMechanics`: no se edita a mano.

| reward_id | Mecánica | Dimensión | Costo |
|---|---|---|---|
| 1 | Pocion de Super Regeneracion de Vida | Afectiva (3) | 75 |
| 2 | Pocion de Super Regeneracion de Mana | Mental (4) | 50 |
| 3 | Pocion de Super Regeneracion de Stamina | Física (2) | 50 |
| 4 | Arandanos Benditos | Física (2) | 40 |
| 5 | Yelmo del Juramento | Mental (4) | 100 |
| 6 | Coraza del Juramento | Afectiva (3) | 100 |
| 7 | Guanteletes del Juramento | Social (1) | 100 |
| 8 | Grebas del Juramento | Física (2) | 100 |

## Opción A — Script, sin abrir Hytale (recomendada)

Requisitos: Windows con PowerShell, una copia del repositorio y una cuenta con rol **admin**,
**researcher** o **developer** en el ambiente que se quiere actualizar.

1. Descargar el repositorio:
   ```powershell
   git clone https://github.com/DanteStormblessed/HytaleLSGmod.git
   cd HytaleLSGmod
   ```
2. Ver qué se va a crear, sin escribir nada. El script pide usuario y contraseña:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\register-mechanics.ps1 -DryRun
   ```
3. Registrar:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\register-mechanics.ps1
   ```
   Al final debe aparecer `OK: las 8 mecanicas del juego <ID> estan listas.`

Notas:
- Por defecto apunta a producción (`https://core.lifesyncgames.info`). Para otro servidor se usa `-BaseUrl https://otro-servidor`.
- Con `-UseLsgClient` no pide contraseña: usa la sesión abierta en la app LSG Client y el ambiente que esta tenga
  (Remote API o Local Docker).
- Es seguro correrlo varias veces: lo que ya existe se informa como "ya existia" y no se toca.
- Si el juego "Hytale" no existe, el script lo crea con el ejecutable `HytaleClient.exe`. LSG Client usa ese
  ejecutable para detectar el juego.

## Opción B — Desde el juego, con `/lsg sync`

1. Instalar el mod (`LifeSync-Games-Mod-<version>.jar`) en Hytale.
2. Abrir LSG Client, elegir el ambiente (Remote API = producción) e iniciar sesión con la cuenta admin.
3. Entrar a un mundo con el mod y escribir `/lsg sync` en el chat.
4. Revisar que las 8 recompensas aparezcan como `+ (creada)` o `= (ya existia)`.

## Opción C — A mano con la API

```bash
# 1) Token
TOKEN=$(curl -s -X POST https://core.lifesyncgames.info/lsg-auth/login \
  -d grant_type=password -d username=USUARIO -d password='CONTRASENA' | jq -r .access_token)

# 2) ID del juego Hytale
curl -s -H "Authorization: Bearer $TOKEN" https://core.lifesyncgames.info/lsg-core-api/videogames | jq '.[] | select(.name=="Hytale")'

# 3) Registrar (reemplazar <ID>)
curl -s -X POST https://core.lifesyncgames.info/lsg-core-api/videogames/<ID>/mechanics/bulk \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  --data-binary @docs/admin/hytale-mechanics.json
```

## Verificar

```bash
curl -s -H "Authorization: Bearer $TOKEN" https://core.lifesyncgames.info/lsg-core-api/videogames/<ID>/mechanics
```

Cada mecánica debe tener `options.reward_id`, `options.attribute_id` y `options.cost_amount`. Si falta alguno,
el botón "Redeem" de LSG Client aparece como "Unavailable".

Después de crear el juego por primera vez, los jugadores que tengan Hytale abierto tienen que reiniciarlo: LSG Client
no recarga el ID del juego mientras está corriendo.

## Cambiar o quitar mecánicas

El registro masivo **no modifica** mecánicas que ya existen. Para cambiar costo, dimensión o `reward_id`:
`PUT /admin/modifiable-mechanics-videogames/{mmvId}` con las nuevas `options`, o desde LSG Client → Admin.

**Nunca dejar en el juego una mecánica que el mod no conozca.** LSG Client descuenta los puntos antes de avisar
al juego, así que el jugador los pierde. El script marca esos casos como `SOBRANTE`. Se borran con
`DELETE /admin/modifiable-mechanics-videogames/{mmvId}`.
