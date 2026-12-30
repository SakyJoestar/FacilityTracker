# Car Facility Tracker

App Android para quien instala accesorios en vehículos y cobra su trabajo por periodos: registra cada instalación, con fotos y precios, y muestra cuánto está pagado y cuánto falta por cobrar.

Está escrita en Kotlin y funciona sin conexión: los cambios se guardan en el teléfono y se envían a Firestore cuando vuelve internet.

## Capturas

| Instalaciones | Formulario | Sin conexión | Exportar a Excel |
|---|---|---|---|
| ![Lista de instalaciones con el resumen del corte](docs/screenshots/instalaciones.png) | ![Formulario de una instalación](docs/screenshots/formulario.png) | ![Aviso de cambios pendientes por sincronizar](docs/screenshots/sin-conexion.png) | ![Diálogo para exportar a Excel](docs/screenshots/exportar-excel.png) |

## Funcionalidades

- **Instalaciones.** Se registran con orden, serie o placa, fecha, sede, vehículo y accesorios. El total se calcula solo: precio de cada accesorio más el incremento de la sede. La lista se puede buscar y filtrar por fecha y estado de pago.
- **Catálogos.** Accesorios, vehículos y sedes se administran aparte, tienen buscador y también se pueden crear desde el formulario de instalación. Cada sede puede limitar qué vehículos ofrece y cada accesorio puede ser solo para algunas marcas, así que la instalación muestra únicamente los accesorios que sirven para el vehículo elegido. Sedes y accesorios se pueden filtrar por marca, y su buscador también encuentra por modelo.
- **Fotos.** Hasta 5 por instalación, desde la cámara o la galería.
- **Cortes de cobro.** Un corte es el rango de fechas que se cobra. Los cortes no se pueden cruzar, y el vigente es el último que ya empezó. La pantalla principal resume lo trabajado, lo pagado y lo pendiente de ese corte.
- **Pagos.** Cada accesorio se marca como pagado o no pagado, y la instalación completa se puede marcar desde la lista. El estado (pagado, incompleto o no pagado) sale de esos datos.
- **Reportes en Excel.** Genera un `.xlsx` con una hoja de resumen y otra de detalle por accesorio, filtrado por corte, fechas o estado de pago. Se guarda en Descargas y se puede compartir.
- **Tutoriales.** Cada pantalla y cada formulario muestra una guía corta la primera vez que se abre. Se pueden volver a ver desde Configuración.
- **Cuenta.** Inicio de sesión con Google o con correo y contraseña, que se puede recuperar por correo. Cada usuario solo accede a sus propios datos, según [`firestore.rules`](firestore.rules).

## Cómo funciona sin conexión

```mermaid
flowchart TD
    A[El usuario guarda un cambio] --> B[(Room: base local)]
    B --> C{¿Hay internet?}
    C -- Sí --> D[(Firestore)]
    C -- No --> E[(Cola: pending_operations)]
    D -. si el envío falla .-> E
    E --> F[SyncManager]
    F -- al volver internet --> D
```

1. **Guardar.** Los repositorios `Offline*` escriben primero en Room, así que el cambio se ve de inmediato.
2. **Encolar.** Si no hay internet o el envío falla, la operación (crear, editar, eliminar o marcar pago) se guarda como JSON en la tabla `pending_operations`. La cola sigue ahí aunque se cierre la app.
3. **Detectar la conexión.** `ConnectivityObserver` solo da la red por buena cuando Android confirma que tiene acceso real a internet, no solo Wi-Fi conectado.
4. **Sincronizar.** `SyncManager` envía la cola en orden de creación cuando vuelve la conexión o al abrir la app con internet. Lo enviado sale de la cola. Lo que falla queda marcado con su error y se reintenta en la siguiente sincronización o a mano desde Configuración.

Un ícono de nube en la barra superior indica si quedan cambios por enviar.

**Límites actuales**

- Sin conexión se ven los catálogos guardados y las 10 instalaciones más recientes, no todo el historial.
- Iniciar sesión, recuperar la contraseña, subir fotos y exportar a Excel requieren internet.
- La sincronización ocurre con la app abierta; no hay una tarea en segundo plano.
- Si dos teléfonos de la misma cuenta crean sin conexión cortes que se cruzan, se guardan los dos y Gestionar cortes avisa para corregir uno.

## Arquitectura y tecnologías

La app usa MVVM con repositorios:

- **Vista** (`view`, `form`, `adapter`, `ui`): una actividad con fragmentos y layouts XML. Muestra el estado que publica cada ViewModel.
- **ViewModel** (`viewmodel`): expone el estado con `StateFlow` y valida los formularios.
- **Repositorios** (`repository`): instalaciones, accesorios, vehículos y sedes tienen cada uno una interfaz con dos implementaciones. `Firebase*` habla con Firestore, y `Offline*` la envuelve y le agrega Room y la cola. Los ViewModel solo conocen la interfaz.

| Tecnología | Para qué se usa |
|---|---|
| Coroutines y Flow | Operaciones asíncronas y estado de las pantallas |
| Hilt | Inyección de dependencias |
| Room | Copia local de los datos y cola de cambios pendientes |
| Firebase Auth y Firestore | Cuentas de usuario y base de datos en la nube |
| Cloudinary y Glide | Subir y guardar las fotos (Cloudinary), y mostrarlas (Glide) |
| FastExcel | Generar los reportes `.xlsx` |
| Gson | Convertir a JSON las operaciones de la cola |
| Navigation, Data Binding y Material | Navegación, acceso a las vistas y componentes visuales |

```text
app/src/main/java/com/example/accessoriesmanager/
├── view, form, adapter, ui   Pantallas, formularios y listas
├── viewmodel                 Estado y validación
├── model                     Datos y reglas de negocio (cortes, pagos, filtros)
├── repository                Acceso a datos: Firebase* y Offline*
├── local                     Room: entidades, DAO y migraciones
├── sync, connectivity        Cola de cambios y detección de internet
├── report                    Reporte de Excel
└── di                        Módulos de Hilt
```

## Pruebas

Hay 161 pruebas unitarias y todas pasan. Se ejecutan sin emulador:

```bash
./gradlew testDebugUnitTest
```

Cubren las reglas de los cortes, los totales y estados de pago, los filtros, las marcas de sedes y accesorios, el buscador de los catálogos, la validación del formulario, los mensajes de error al iniciar sesión, la conversión entre los modelos y Room, y la reconexión de los listeners de Firestore. `SyncManager`, los repositorios y las pantallas todavía no tienen pruebas automáticas.

## Instalación

**Requisitos:** JDK 17, Android SDK 35, una versión de Android Studio compatible con el plugin de Android 8.9 y un dispositivo o emulador con Android 13 (API 33) o superior.

1. Clona el repositorio y ábrelo en Android Studio:

   ```bash
   git clone https://github.com/SakyJoestar/FacilityTracker.git
   ```

2. Configura **Firebase**:
   - Crea un proyecto y registra una app Android con el paquete `io.github.sakyjoestar.facilitytracker`.
   - Agrega la huella SHA-1 de tu clave de depuración (`./gradlew signingReport`). La necesita el inicio con Google.
   - En Authentication, activa los proveedores Google y Correo electrónico/contraseña. Después crea la base de datos de Firestore.
   - Descarga `google-services.json` y ponlo en `app/`. Hazlo después de activar Google, porque el archivo debe incluir el ID de cliente web.
   - Publica las reglas con Firebase CLI: `firebase deploy --only firestore:rules --project <id-de-tu-proyecto>`.

3. Configura **Cloudinary**: crea un *upload preset* de tipo *unsigned* y agrega estas líneas a `local.properties`, en la raíz del proyecto:

   ```properties
   CLOUDINARY_CLOUD_NAME=tu_cloud_name
   CLOUDINARY_UPLOAD_PRESET=tu_upload_preset
   ```

4. Ejecuta la app desde Android Studio, o instálala con `./gradlew installDebug`.

### Generar el APK firmado

El APK que se entrega se firma con una clave propia. Android solo instala una actualización si lleva la misma firma que la versión instalada, así que guarda una copia de la clave y de sus contraseñas fuera del computador.

1. Crea la clave una sola vez, fuera de la carpeta del proyecto. `keytool` viene con el JDK y te pedirá la contraseña:

   ```bash
   keytool -genkeypair -v -keystore <ruta>/facility-tracker.jks -alias facility-tracker -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Car Facility Tracker"
   ```

2. Crea `keystore.properties` en la raíz del proyecto. En Windows, escribe la ruta con `/`:

   ```properties
   storeFile=<ruta>/facility-tracker.jks
   storePassword=tu_contraseña
   keyAlias=facility-tracker
   keyPassword=tu_contraseña
   ```

3. Agrega en Firebase la huella SHA-1 de esta clave (`./gradlew signingReport`, variante `release`) y vuelve a descargar `google-services.json`. Sin ese paso falla el inicio con Google.

4. Sube `versionCode` en `app/build.gradle.kts` y ejecuta `./gradlew assembleRelease`. El APK queda en `app/build/outputs/apk/release/app-release.apk`. Si se llama `app-release-unsigned.apk`, falta `keystore.properties`.

`google-services.json`, `local.properties`, `keystore.properties` y la clave están en `.gitignore`: no los subas al repositorio.

## Autor

Samuel Galindo Cuevas · [LinkedIn](https://www.linkedin.com/in/samuel-galindo-cuevas/)
