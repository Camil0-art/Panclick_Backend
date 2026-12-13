
# Panclick Backend

## Descripción del proyecto

Panclick es una aplicación web orientada a la gestión comercial y operativa de panaderías y pastelerías artesanales.

El backend proporciona una API REST encargada de gestionar la lógica de negocio, la persistencia de datos, la autenticación, la autorización y la comunicación con el frontend de la aplicación.

El proyecto busca optimizar los procesos de comercialización, gestión de pedidos, control de inventario y administración de ventas.

## Objetivo general

Desarrollar un backend seguro, organizado, escalable y mantenible que permita centralizar las operaciones comerciales y administrativas de Panclick.

## Tecnologías utilizadas

| Tecnología | Versión o descripción |
|---|---|
| Java | JDK 27.0.1.1 |
| Spring Boot | 4.0.10 |
| Spring Security | Autenticación y autorización |
| Spring Data JPA | Acceso y persistencia de datos |
| Hibernate | Mapeo objeto-relacional |
| MySQL | Sistema gestor de bases de datos |
| Maven | Gestión de dependencias |
| Maven Wrapper | Compilación y ejecución |
| JUnit | Pruebas automatizadas |
| Git | Control de versiones |
| GitHub | Repositorio remoto |

## Arquitectura del backend

El proyecto utiliza una arquitectura organizada por módulos funcionales y responsabilidades, aplicando la separación de capas.

| Capa | Responsabilidad |
|---|---|
| Controller | Exposición de endpoints REST |
| Service | Implementación de la lógica de negocio |
| Repository | Acceso a la base de datos |
| Model | Representación de entidades |
| DTO | Transferencia y validación de datos |
| Security | Autenticación y autorización |
| Configuration | Configuración de componentes |
| Test | Verificación automatizada |

## Alcance funcional

El alcance del backend contempla los siguientes módulos:

- Gestión de usuarios y roles.
- Autenticación y autorización.
- Recuperación de contraseñas.
- Gestión de perfiles.
- Gestión de categorías.
- Gestión de productos.
- Gestión de promociones.
- Gestión de inventario.
- Gestión del carrito de compras.
- Gestión de pedidos.
- Gestión de horarios y modalidades de entrega.
- Gestión de pagos y métodos de pago.
- Gestión de devoluciones.
- Gestión de ventas presenciales.
- Gestión de comprobantes de venta.
- Generación de reportes.
- Gestión de privacidad y tratamiento de datos personales.
- Gestión de incidencias.

La inclusión de un módulo en este alcance no implica que su implementación o validación funcional haya finalizado.

## Roles del sistema

### Administrador

Responsable de la gestión administrativa y operativa del sistema, incluyendo usuarios, productos, inventario, pedidos, ventas y reportes.

### Vendedor

Responsable de gestionar las operaciones comerciales autorizadas, ventas presenciales, pedidos, pagos y devoluciones.

### Cliente

Usuario autorizado para consultar productos, gestionar su carrito, realizar pedidos y consultar la información de sus propias operaciones.

## Seguridad y privacidad

El proyecto contempla los siguientes mecanismos de seguridad:

- Autenticación mediante Spring Security.
- Cifrado irreversible de contraseñas mediante BCrypt.
- Control de acceso basado en roles.
- Validación de datos de entrada.
- Protección contra solicitudes CSRF.
- Control de sesiones.
- Limitación de solicitudes por dirección IP.
- Recuperación segura de contraseñas.
- Protección de credenciales mediante configuración externa.
- Control de acceso a información personal.
- Gestión de autorizaciones de tratamiento de datos.

## Estructura general del repositorio

```text
Panclick_Backend/
├── .mvn/
│   └── wrapper/
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   └── com/
│   │   │       └── panclick/
│   │   └── resources/
│   │       └── application.properties
│   └── test/
│       └── java/
├── .gitattributes
├── .gitignore
├── mvnw
├── mvnw.cmd
├── pom.xml
└── README.md
```

## Requisitos de ejecución

- Java JDK compatible con la configuración del proyecto.
- MySQL Server.
- Git.
- Base de datos previamente configurada.
- Credenciales autorizadas de acceso a MySQL.
- Archivo local de configuración de variables privadas.

## Instalación y ejecución

### Clonar el repositorio

```bash
git clone https://github.com/Camilo-art/Panclick_Backend.git
```

### Acceder al proyecto

```bash
cd Panclick_Backend
```

### Configurar el entorno local

La configuración privada debe establecerse localmente mediante las variables requeridas por Spring Boot.

Las credenciales, los scripts SQL y los respaldos de la base de datos no se distribuyen mediante este repositorio.

### Ejecutar el backend en Windows

```powershell
.\mvnw.cmd spring-boot:run
```

### Ejecutar el backend en Linux o macOS

```bash
./mvnw spring-boot:run
```

### Dirección local del servidor

```text
http://localhost:8080
```

## Pruebas automatizadas

Para ejecutar las pruebas automatizadas:

```powershell
.\mvnw.cmd test
```

Las pruebas que requieren persistencia deben ejecutarse en un entorno de pruebas controlado, nunca directamente sobre una base de datos con información real.

## Control de versiones

El proyecto utiliza Git y GitHub para gestionar el código fuente.

| Rama | Propósito |
|---|---|
| main | Integración principal del proyecto |
| feature/* | Desarrollo de funcionalidades |
| fix/* | Corrección de errores |
| docs/* | Actualización de documentación |
| test/* | Desarrollo y mantenimiento de pruebas |
| refactor/* | Mejoras estructurales del código |

Los cambios se integran mediante Pull Requests y commits descriptivos.

## Archivos excluidos del repositorio

Por motivos de seguridad y privacidad, no se publican:

- Archivos .env.
- Archivos .env.example.
- Credenciales privadas.
- Scripts SQL.
- Respaldos de bases de datos.
- Registros privados de ejecución.
- Archivos temporales.
- Archivos generados durante la compilación.

## Estado actual del proyecto

**En desarrollo.**

Últimas verificaciones registradas:

- Compilación exitosa de 301 archivos Java.
- Compilación exitosa de 48 archivos de pruebas.
- Detección de 36 repositorios JPA.
- Publicación inicial del backend en GitHub.
- Integración inicial del código fuente con la rama main.

### Actividades pendientes

- Corregir la autenticación con MySQL.
- Validar la conexión con la base de datos original.
- Verificar la estructura mediante Hibernate.
- Ejecutar las pruebas automatizadas de regresión.
- Finalizar la transición de la base de datos.
- Implementar la decisión técnica DT-05.
- Completar las funcionalidades pendientes.
- Integrar el backend con el frontend.
- Realizar las pruebas finales del sistema.

## Contexto académico

Proyecto desarrollado en el marco del programa de formación de Análisis y Desarrollo de Software (ADSO) del Servicio Nacional de Aprendizaje (SENA).

## Repositorio

[Panclick Backend](https://github.com/Camilo-art/Panclick_Backend)

---

**Panclick — Gestión digital para panaderías y pastelerías.**
