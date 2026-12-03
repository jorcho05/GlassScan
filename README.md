# GlassScan

Escáner de documentos para Android (Pixel 10a) inspirado en el flujo de CamScanner, con interfaz estilo "Liquid Glass" y PDF sin marcas de agua.

## Funciones
- Cámara con detección de bordes en vivo, disparo automático cuando la hoja está quieta, flash y modo de varias páginas.
- Importación desde la Galería, desde Archivos o compartiendo una imagen a GlassScan desde otra app.
- Recorte con esquinas y bordes arrastrables, lupa de precisión, "Auto" y "Todo".
- Corrección de perspectiva con estimación de la proporción real del papel.
- Filtros: Original, Mejorado (elimina sombras y deja el papel blanco), Nítido, Aclarar, Grises, B/N.
- Editor: girar, recortar de nuevo, añadir páginas, reordenar, eliminar, renombrar.
- Exportación a PDF (A4, Carta, Legal o ajustada a la imagen; márgenes; calidad) en `Descargas/GlassScan`, compartir el PDF o guardar/compartir JPG.

## Compilar
```
set JAVA_HOME=C:\Program Files\Android\Android Studio\jbr
gradlew assembleRelease
```
APK para el Pixel: `app/build/outputs/apk/release/app-arm64-v8a-release.apk`.

**Importante:** guarda la carpeta `keystore/`. Para instalar actualizaciones encima de la app sin perder tus documentos, hay que firmarlas con esa misma clave.

## Código
- `scan/DocumentDetector.kt`: detección de la hoja (OpenCV, varios métodos con consenso).
- `scan/ImageProcessor.kt`: corrección de perspectiva y filtros.
- `scan/PdfWriter.kt`: escritor de PDF propio que incrusta los JPEG directamente.
- `ui/glass/Glass.kt`: componentes Liquid Glass (desenfoque de fondo con Haze).
