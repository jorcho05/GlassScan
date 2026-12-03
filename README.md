<div align="center">

<img src="docs/icon.png" width="112" alt="Icono de GlassScan" />

# GlassScan

**Escáner de documentos para Android, con interfaz Liquid Glass y PDF sin marcas de agua.**

Haz una foto o elige una de tu galería: GlassScan detecta la hoja, la endereza, limpia las sombras y la encaja en una página de PDF. Todo se procesa en tu móvil, sin conexión.

[![Descargar APK](https://img.shields.io/badge/Descargar-APK-4C6FFF?style=for-the-badge&logo=android&logoColor=white)](https://github.com/jorcho05/GlassScan/releases/latest/download/GlassScan.apk)

[![Última versión](https://img.shields.io/github/v/release/jorcho05/GlassScan?label=versi%C3%B3n&color=7B5CFF)](https://github.com/jorcho05/GlassScan/releases/latest)
[![Descargas](https://img.shields.io/github/downloads/jorcho05/GlassScan/total?label=descargas&color=4C6FFF)](https://github.com/jorcho05/GlassScan/releases)
![Android 10+](https://img.shields.io/badge/Android-10%2B-34A853?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

</div>

---

<p align="center">
  <img src="docs/antes-despues.jpg" width="760" alt="Una factura fotografiada en ángulo sobre una mesa y el resultado: la hoja recta, recortada y con el fondo blanco" />
</p>

## Capturas

| Biblioteca | Ajuste de bordes | Resultado | Exportar |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/biblioteca.jpg" width="200" alt="Biblioteca de documentos" /> | <img src="docs/screenshots/recorte.jpg" width="200" alt="Pantalla de recorte con las esquinas detectadas" /> | <img src="docs/screenshots/resultado.jpg" width="200" alt="Página escaneada con filtros" /> | <img src="docs/screenshots/exportar.jpg" width="200" alt="Opciones de exportación a PDF" /> |

## Funciones

**Captura**
- Cámara con detección de la hoja **en tiempo real**: el contorno se dibuja sobre la vista previa.
- **Disparo automático** cuando el documento está quieto (se puede desactivar), flash y modo de **varias páginas**.
- Importa fotos desde la **Galería**, desde **Archivos**, o compártelas a GlassScan desde cualquier app (WhatsApp, Google Fotos…).

**Recorte y enderezado**
- Detección automática de las cuatro esquinas, ajustable a mano con **lupa de precisión** en esquinas y bordes.
- **Corrección de perspectiva** que estima la proporción real del papel: una hoja A4 fotografiada en ángulo sale como un A4, no estirada.

**Filtros**
- **Mejorado**: elimina sombras y deja el papel blanco con colores vivos.
- **Nítido**, **Aclarar**, **Grises**, **B/N** (blanco y negro de alto contraste) y **Original**, cada uno con vista previa en miniatura.

**Edición**
- Girar, volver a recortar, añadir páginas, reordenar, eliminar y renombrar.
- Biblioteca con búsqueda por nombre.

**Exportación**
- PDF en **A4, Carta, Legal** o **ajustado** a la forma del documento, con márgenes opcionales y tres niveles de calidad.
- Las imágenes se incrustan en JPEG directamente: **PDF ligeros y sin ninguna marca de agua**.
- Guarda en `Descargas/GlassScan`, comparte el PDF, o exporta las páginas como JPG.

## Privacidad

- GlassScan **no tiene permiso de acceso a Internet**: ninguna imagen ni documento sale de tu móvil.
- El único permiso que pide es la **cámara**. La galería se abre con el selector de fotos de Android, así que la app solo ve las fotos que tú eliges.
- Sin cuentas, sin anuncios, sin estadísticas de uso.

## Instalación

1. Desde el móvil, descarga **[GlassScan.apk](https://github.com/jorcho05/GlassScan/releases/latest/download/GlassScan.apk)**.
2. Ábrelo y, si Android lo pide, permite **instalar aplicaciones de esta fuente**.
3. Si Google Play Protect avisa de que la app no es conocida, pulsa **Más detalles → Instalar de todos modos**. Es normal en apps que no vienen de Play Store.

**Requisitos:** Android 10 o superior y un móvil de 64 bits (arm64), es decir, prácticamente cualquier móvil de los últimos años. Desarrollada y probada pensando en el **Google Pixel 10a**.

Para actualizar, instala el APK nuevo encima del anterior: tus documentos se conservan.

## Cómo funciona

```mermaid
flowchart LR
    A[Foto de cámara<br/>o galería] --> B[Detección de la hoja<br/>OpenCV]
    B --> C[Ajuste manual<br/>opcional]
    C --> D[Corrección de<br/>perspectiva]
    D --> E[Filtro<br/>Mejorado, B/N…]
    E --> F[PDF / JPG]
```

- **Detección de bordes.** Sobre una copia reducida de la imagen se combinan varios métodos (Canny adaptativo, un "cierre" morfológico que borra el texto del papel y umbral de Otsu) en el canal de grises y en cada canal de color. Cada método propone cuadriláteros, y gana aquel en el que **coinciden más métodos**. Así un falso positivo aislado, como el borde de una mesa, no gana solo por ser más grande. En la cámara se analizan unos 9 fotogramas por segundo.
- **Proporción real.** Además de enderezar la hoja, se estima la distancia focal a partir del propio cuadrilátero (método de Zhang y He, *Whiteboard scanning and image enhancement*) para recuperar la proporción real del papel. Si la estimación no es fiable, se usa la longitud de los lados.
- **Filtro "Mejorado".** Calcula el fondo de cada canal (dilatación + mediana a baja resolución, lo que elimina el texto) y divide la imagen por él. Las sombras y la iluminación irregular desaparecen y el papel queda blanco uniforme.
- **PDF.** Un escritor de PDF propio incrusta los JPEG tal cual (filtro `DCTDecode`), sin volver a comprimir con pérdida en calidad máxima, y centra cada página en la hoja elegida con orientación automática.

## Compilar desde el código

Requisitos: **Android Studio** reciente (2025.1 «Narwhal» o posterior) o JDK 17+ con el Android SDK 36.

```bash
git clone https://github.com/jorcho05/GlassScan.git
cd GlassScan
./gradlew assembleDebug          # APK de depuración, listo para instalar
```

El APK aparece en `app/build/outputs/apk/debug/`. Se genera uno por arquitectura: `arm64-v8a` para móviles reales y `x86_64` para el emulador.

<details>
<summary><b>Compilar la versión release firmada</b></summary>

Crea `keystore/keystore.properties` (esta carpeta está excluida de Git) con tu propia clave:

```properties
storeFile=../keystore/mi-clave.jks
storePassword=********
keyAlias=mi-alias
keyPassword=********
```

y ejecuta `./gradlew assembleRelease`. Sin ese archivo, la release se genera sin firmar.
</details>

## Tecnologías

| | |
|---|---|
| Lenguaje | Kotlin 2.2 |
| Interfaz | Jetpack Compose + Material 3 |
| Efecto cristal | [Haze](https://github.com/chrisbanes/haze) (desenfoque del fondo en tiempo real) |
| Cámara | CameraX 1.5 |
| Visión artificial | [OpenCV](https://opencv.org/) 4.12 |
| Compilación | Gradle 8.14 · Android Gradle Plugin 8.13 · minSdk 29 · targetSdk 36 |

Las librerías nativas están alineadas a **16 KB**, como exige Android 15+ en los dispositivos nuevos.

## Estructura del proyecto

```
app/src/main/java/com/glassscan/app/
├── data/            Modelos (documento, página, cuadrilátero) y almacenamiento
├── scan/
│   ├── DocumentDetector.kt   Detección de la hoja
│   ├── ImageProcessor.kt     Perspectiva, proporción real y filtros
│   ├── PdfWriter.kt          Generador de PDF
│   └── Exporter.kt           Guardar en Descargas, compartir, galería
└── ui/
    ├── glass/       Componentes Liquid Glass (paneles, botones, hojas)
    ├── screens/     Biblioteca, Cámara, Recorte, Editor
    └── AppViewModel.kt       Navegación y flujo de escaneo
```

## Ideas futuras

- Reconocimiento de texto (OCR) en el propio dispositivo para buscar dentro de los documentos.
- PDF protegidos con contraseña.
- Carpetas y etiquetas.

---

<sub>GlassScan es un proyecto independiente. No está afiliado a CamScanner ni a ninguna otra aplicación de escaneo, y no usa su código. Construido con OpenCV y Haze, ambas bajo licencia Apache 2.0.</sub>
