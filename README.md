# Cinematik

Guía de cine y series para Android TV y Google TV. Buscás un título, ves su ficha completa y la app te dice en qué plataformas está disponible en Argentina y abre esa plataforma directamente en el título.

Cinematik no reproduce ni aloja video. Toda la reproducción ocurre en las apps oficiales de cada plataforma, con la cuenta que el usuario tenga en ellas.

**Sitio:** https://cinematik-tv.pages.dev · **Descarga:** [cinematik.apk](https://github.com/nhsiciliano/cinematik-tvapp/releases/latest/download/cinematik.apk)

![Inicio de Cinematik: destacado de Breaking Bad sobre la fila "Popular en Netflix"](docs/capturas/inicio.jpg)

![Ficha de Rocky con su puntuación y las plataformas donde verla en Argentina](docs/capturas/ficha.jpg)

Las capturas muestran imágenes y datos de TMDB, que pertenecen a sus respectivos dueños.

## Qué hace

- **Inicio** con un destacado que sigue al póster enfocado y filas de tendencias, estrenos en cines, películas y series populares.
- **Filas por plataforma**: lo más popular incluido en la suscripción de Netflix, Prime Video, Disney+, HBO Max, Apple TV y Paramount+.
- **Búsqueda** por texto o por voz, con el micrófono del control remoto.
- **Exploración por género**, sin escribir: 20 géneros, con películas y series incluidas en esas seis plataformas.
- **Ficha de título** con puntuación de usuarios, sinopsis, dirección o creadores y reparto con fotos.
- **Dónde verla en Argentina**, separado en suscripción, gratis, gratis con publicidad, alquiler y compra.
- **Apertura directa**: un botón por plataforma que abre su app en ese título.
- **Tráiler** en YouTube y, para series, **temporadas y episodios**.

Toda la interfaz está pensada para control remoto: flechas, OK y Atrás.

## De dónde salen los datos

| Dato | Fuente |
|---|---|
| Fichas, imágenes, reparto, puntuación, tráilers, temporadas | API de [TMDB](https://www.themoviedb.org/) |
| Disponibilidad por plataforma en Argentina | TMDB, que la obtiene de [JustWatch](https://www.justwatch.com/) |
| Identificador de cada título dentro de cada plataforma | [Wikidata](https://www.wikidata.org/), consultado por el id de TMDB |

TMDB informa en qué plataformas está un título, pero no su identificador dentro de cada una. Cinematik lo busca en Wikidata y con él arma el enlace que abre la app en el título. Si Wikidata no lo tiene o tarda más de seis segundos, se abre la plataforma en su pantalla de inicio; si la app no está instalada, se abre su ficha en Play Store. La app nunca abre un navegador.

### Plataformas

Probado en un Philips Google TV con Android 14.

| Plataforma | Abre el título directamente |
|---|---|
| Netflix, Prime Video, Disney+, HBO Max, Apple TV | Sí, comprobado en el televisor |
| Paramount+, Mercado Play | No: abre la app en su inicio |
| Pluto TV, ViX, Plex, MUBI, Claro video, Filmzie, Crunchyroll | No, y el nombre de paquete de la app de TV no está confirmado |
| Flow | Acceso "Abrir Flow" en cada ficha, sin datos de disponibilidad |

Las plataformas que TMDB devuelve y que no están en esta lista se muestran como solo informativas.

## Requisitos

- Android Studio reciente, o el SDK de Android con la plataforma 37.2 y build-tools.
- Un JDK compatible con Android Gradle Plugin 9.5. El proyecto se compila con el JDK 25 que trae Android Studio.
- Una clave de API de TMDB, gratuita. Se obtiene con una cuenta en themoviedb.org, en Ajustes → API.
- Un televisor o emulador con Android TV o Google TV, Android 8.0 (API 26) o superior.

## Configuración

La app puede leer de TMDB de dos maneras. Ninguna clave está en el repositorio: se configuran en `local.properties`, en la raíz del proyecto, que git ignora.

**Con clave propia, para desarrollo.** La clave queda dentro del instalable, así que sirve solo para compilaciones que no salen de tu máquina:

```properties
sdk.dir=/ruta/a/tu/Android/sdk
tmdb.apiKey=TU_CLAVE_DE_TMDB
```

**A través del proxy, para distribuir.** La clave vive en un servidor y el instalable no la contiene. El proxy está en la carpeta [`proxy/`](proxy/), con sus instrucciones de despliegue:

```properties
sdk.dir=/ruta/a/tu/Android/sdk
tmdb.proxyUrl=https://cinematik-proxy.TU-SUBDOMINIO.workers.dev/tmdb/
```

Si están las dos, gana el proxy y la clave no se compila. También se pueden pasar por las variables de entorno `TMDB_PROXY_URL` y `TMDB_API_KEY`. Sin ninguna, la app compila pero muestra un aviso en lugar de cargar datos.

## Compilar e instalar

Si no tenés Java en el `PATH`, apuntá `JAVA_HOME` al que trae Android Studio. En macOS:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
```

Hay dos variantes útiles:

| Variante | Comando | Para qué |
|---|---|---|
| `debug` | `./gradlew :app:assembleDebug` | Depurar. En un televisor arranca lento |
| `fast` | `./gradlew :app:assembleFast` | Usar y medir. Código optimizado, firmado con la clave de depuración |

En el televisor de prueba, la variante `debug` tardó 6,8 segundos en mostrar la primera pantalla y la `fast` 0,9 segundos. Para uso real conviene `fast`.

Instalar en un televisor con la depuración por red activada:

```bash
adb connect IP_DEL_TELEVISOR:5555
adb install -r app/build/outputs/apk/fast/app-fast.apk
```

Abrir una ficha directamente, sin navegar, con el id de TMDB:

```bash
adb shell am start -n com.cinematik.app/.MainActivity --es type movie --ei id 1366    # Rocky
adb shell am start -n com.cinematik.app/.MainActivity --es type tv --ei id 100088     # The Last of Us
```

Para ver los pedidos de red y el enlace que resuelve cada botón de plataforma:

```bash
adb logcat -s CinematikNet
```

## Pruebas

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
```

Las pruebas unitarias cubren el parseo de las respuestas de TMDB y Wikidata, el armado de enlaces por plataforma, el catálogo de géneros, la composición de las filas del inicio y las carreras entre pedidos. La navegación con el control remoto no tiene pruebas automáticas: se verifica a mano en un emulador o televisor.

## Estructura

```
app/src/main/kotlin/com/cinematik/app/
├── MainActivity.kt          Navegación entre pantallas
├── data/
│   ├── TmdbRepository.kt    Pedidos a la API de TMDB
│   ├── TmdbModels.kt        Modelos de las respuestas
│   ├── WikidataRepository.kt  Identificadores por plataforma
│   ├── StreamingIdLookup.kt   Espera acotada de esos identificadores
│   ├── Genres.kt            Géneros en español sobre las dos listas de TMDB
│   └── Http.kt              Cliente HTTP, caché en disco y registro de tiempos
├── providers/
│   ├── ProviderCatalog.kt   Plataformas conocidas, paquetes y enlaces
│   └── AppLauncher.kt       Apertura de apps y respaldo en Play Store
└── ui/
    ├── HomeScreen.kt        Inicio
    ├── SearchScreen.kt      Búsqueda, voz y géneros
    ├── DetailScreen.kt      Ficha de título
    ├── SeasonsScreen.kt     Temporadas y episodios
    └── Components.kt        Tema, tipografía y componentes compartidos
```

Fuera de la app, la carpeta `proxy/` contiene el servicio intermedio hacia TMDB, un Worker de Cloudflare en TypeScript.

Tecnologías: Kotlin, Jetpack Compose for TV (`androidx.tv.material3`), Ktor con OkHttp, kotlinx.serialization y Coil.

Para agregar una plataforma hay que sumarla en `ProviderCatalog.kt` y declarar su paquete en el bloque `<queries>` de `AndroidManifest.xml`; sin esa declaración Android no deja saber si la app está instalada.

## Limitaciones conocidas

- **La disponibilidad es solo para Argentina.** La región está fija en `TmdbRepository.REGION`.
- **Compilada con `tmdb.apiKey`, la clave de TMDB queda dentro del instalable.** Para distribuir la app hay que compilarla con `tmdb.proxyUrl`.
- **Wikidata no tiene identificadores para todos los títulos** y su servicio de consultas respondió entre 0,9 y 9 segundos desde un televisor. En esos casos la plataforma se abre en su inicio.
- **"Popular" es el puntaje de TMDB**, no el ranking de cada plataforma, que ninguna publica.
- **Los géneros de series son más amplios que su nombre.** TMDB no tiene "Bélica" para series sino "Guerra y política"; lo mismo pasa con Acción y Aventura, y con Fantasía y Ciencia ficción.
- **Las plataformas de las filas y de los géneros son seis fijas.** La app no sabe a cuáles está suscripto el usuario.
- **El foco inicial de la ficha** cae en la primera plataforma que lista TMDB, que puede ser una solo informativa.
- **Las sinopsis de más de unos 1000 caracteres se cortan.**

## Atribuciones

Información obtenida de TMDB. Esta app no está avalada ni certificada por TMDB.

La disponibilidad por plataforma proviene de JustWatch a través de TMDB. Los identificadores por plataforma provienen de Wikidata, publicados bajo CC0.

Cinematik no tiene relación con Netflix, Amazon, Disney, Warner Bros. Discovery, Apple, Paramount, Google ni con ninguna otra plataforma mencionada. Sus nombres y logotipos pertenecen a sus dueños y se usan solo para identificar dónde está disponible cada título.

La tipografía es [Manrope](https://github.com/googlefonts/manrope), bajo SIL Open Font License 1.1; el texto de la licencia está en `app/src/main/assets/licenses/`.

## Licencia

El código de este repositorio se publica bajo la licencia MIT. Ver [LICENSE](LICENSE).

La licencia cubre el código de Cinematik. No cubre los datos ni las imágenes de TMDB, JustWatch o Wikidata, que se rigen por los términos de cada servicio y que quien use este código debe aceptar por su cuenta.
