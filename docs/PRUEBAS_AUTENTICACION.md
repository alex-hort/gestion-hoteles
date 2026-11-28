# Documento de pruebas — Autenticación y manejo de sesiones (Proyecto 07)

Herramientas: colección de Postman `postman/Hotel-Paraiso-Autenticacion.postman_collection.json`, pruebas automáticas
`AutenticacionApiTests` (`mvn test`) y la interfaz web. Llene la columna **Evidencia** con el nombre de su captura.

## Cuentas de prueba (se crean al arrancar con datos de ejemplo)
| Rol | Correo | Contraseña |
|---|---|---|
| Administrador | admin@hotelparaiso.mx (o `ADMIN_EMAIL`) | Admin#2026 (o `ADMIN_PASSWORD`) |
| Huésped | maria.lopez@correo.mx | Huesped#2026 |

## Casos exitosos
| # | Caso | Pasos | Resultado esperado | Evidencia |
|---|---|---|---|---|
| E1 | Registro | Crear cuenta con datos válidos | 201; pantalla «Revise su correo»; usuario con `verificado=false` y contraseña como hash BCrypt (`$2a$12$…`) en la BD | |
| E2 | Correo de verificación | Revisar Gmail | Llega el correo «Confirme su cuenta · Hotel Paraíso» con botón | |
| E3 | Verificar correo | Abrir el enlace | Pantalla «Cuenta verificada»; `verificado=true` y el token se borra | |
| E4 | Iniciar sesión (correo) | Correo → Siguiente → contraseña | 200 con JWT; menú según el rol | |
| E5 | Iniciar sesión (teléfono) | Elegir «Teléfono» | 200 con JWT | |
| E6 | Redirección al acceso | Sin sesión abrir /reservaciones/nueva | Lleva a «Iniciar sesión» y, al entrar, regresa a la reservación | |
| E7 | Huésped reserva | Nueva reservación o asistente IA | 201; aparece en «Mis reservaciones» | |
| E8 | Huésped solo ve lo suyo | GET /api/reservaciones con su token | Solo sus reservaciones | |
| E9 | Administrador | Entrar como admin | Llega al Dashboard; ve reservaciones de ambas sucursales, check-in/check-out, reportes y usuarios | |
| E10 | Administrador | Entrar como admin → Usuarios | Puede cambiar roles, desactivar, desbloquear y reenviar verificación | |
| E11 | Cerrar sesión | Botón «Cerrar sesión» | El token anterior responde 401 en /api/auth/yo | |
| E12 | Recordarme | Marcar «Mantener la sesión» | La sesión sobrevive al cerrar el navegador (7 días) | |

## Casos de error
| # | Caso | Resultado esperado | Evidencia |
|---|---|---|---|
| F1 | Iniciar sesión sin verificar el correo | 403 `CUENTA_NO_VERIFICADA` + opción «Reenviar enlace» | |
| F2 | Contraseña incorrecta / usuario inexistente | 401 `CREDENCIALES_INVALIDAS` con el mismo mensaje genérico | |
| F3 | 5 intentos fallidos | 423 `CUENTA_BLOQUEADA` durante 15 minutos | |
| F4 | Correo ya registrado | 409 | |
| F5 | Contraseña débil (sin mayúscula, número o símbolo) | 400 con mensaje en `errores.password` | |
| F6 | Contraseñas distintas / sin aceptar términos | 400 | |
| F7 | Enlace de verificación inválido o reutilizado | 400 `ENLACE_INVALIDO` | |
| F8 | Enlace expirado (más de 24 h) | 410 `ENLACE_EXPIRADO` + formulario para pedir otro | |
| F9 | Ruta protegida sin token / token alterado | 401 `NO_AUTENTICADO` | |
| F10 | Token expirado | 401 «Su sesión expiró» y la interfaz regresa a la página de acceso | |
| F11 | Huésped intenta crear un hotel, ver usuarios o consultas | 403 `SIN_PERMISO` (aunque llame la API directamente desde Postman) | |
| F12 | Huésped intenta ver la reservación de otro | 403 | |
| F13 | Huésped intenta abrir /api/admin/dashboard o /api/admin/reportes | 403 | |
| F14 | Usar el token después de cerrar sesión o de un cambio de rol | 401 | |
| F15 | Cuenta desactivada por el administrador | 403 `CUENTA_DESACTIVADA`; sus sesiones abiertas dejan de funcionar | |
