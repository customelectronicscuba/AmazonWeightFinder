# Amazon Weight Finder

Aplicación Android nativa (Kotlin) para recibir enlaces de Amazon.com desde el menú Compartir, extraer el ASIN, intentar leer pesos publicados en la ficha pública y guardar las consultas localmente.

## Qué incluye
- Recepción de enlaces mediante Android Sharesheet (`ACTION_SEND`) y enlaces `VIEW`.
- Extracción del ASIN de URLs habituales de Amazon.
- Lectura de campos de peso cuando aparecen en JSON-LD, tablas o viñetas de detalles.
- Base de datos SQLite local para consultas repetidas sin Internet.
- Introducción manual del peso cuando Amazon no lo publica.
- Conversión del peso del producto a kilogramos.

## Importante
- La primera consulta de un producto nuevo necesita Internet.
- Las consultas guardadas se muestran sin conexión.
- Amazon puede bloquear solicitudes automatizadas, exigir CAPTCHA o cambiar el HTML. Esta app no elude controles de acceso. Si no puede leer la página, se puede guardar el peso manualmente.
- La aplicación no usa APIs de pago ni servidor propio.
- El peso mostrado solo se considera disponible cuando se encuentra un valor explícito; no se estima ni inventa.

## Compilar
1. Instala Android Studio (versión compatible con Android Gradle Plugin 8.7.3).
2. Abre la carpeta del proyecto.
3. Permite que Gradle descargue las dependencias gratuitas (Jsoup).
4. Selecciona Build > Build Bundle(s) / APK(s) > Build APK(s).
5. El APK de depuración aparecerá en `app/build/outputs/apk/debug/app-debug.apk`.

Requisitos: JDK 17 y Android SDK Platform 35.

## Paquete
`com.cec.amazonweightfinder`
