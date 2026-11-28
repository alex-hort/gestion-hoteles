# Guía paso a paso: llaves de prueba de Stripe

El checkout de **Hotel Paraíso** usa **Stripe en modo de prueba** (Payment Intents + Stripe Elements). En modo de prueba
no se mueve dinero real y **no necesitas dar de alta una cuenta bancaria**.

> Sin llaves el sistema funciona igual con una **simulación local** que solo acepta las tarjetas de prueba oficiales
> (útil para la demostración en clase sin internet). En cuanto pongas las llaves, se usa Stripe de verdad.

## 1. Crear una cuenta
1. Entra a <https://stripe.com> y elige **Registrarse / Sign up**.
2. Confirma tu correo. **No es necesario activar la cuenta** ni agregar datos bancarios para hacer pruebas.

## 2. Activar el modo de prueba
En el **Dashboard** de Stripe activa el interruptor **«Modo de prueba» / «Test mode»** (esquina superior derecha;
en cuentas nuevas también aparece como *Sandbox*). Todo lo que veas en naranja/“Test” es de prueba.

## 3. Acceder a las claves de API
Menú lateral izquierdo → **Desarrolladores (Developers)** → **Claves de API (API keys)**.

## 4. Copiar las llaves
| Llave | Empieza con | Dónde se usa |
|---|---|---|
| **Publishable key** | `pk_test_...` | En el **cliente (frontend)** para inicializar el formulario seguro de Stripe (Stripe Elements). El backend se la entrega al navegador en `GET /api/pagos/config`. |
| **Secret key** | `sk_test_...` | Solo en el **servidor (backend)**: crea los PaymentIntents, consulta el resultado del cobro y hace reembolsos. **Nunca** la pongas en el frontend ni la subas a GitHub. |

Para ver la secret key da clic en **«Revelar clave de prueba» / «Reveal test key»**.

## 5. Variables de entorno (`backend/.env`)
```bash
cd backend
cp .env.example .env
```
Edita `.env`:
```dotenv
STRIPE_PUBLISHABLE_KEY=pk_test_51...
STRIPE_SECRET_KEY=sk_test_51...
```
Carga las variables y arranca:
```bash
# Linux / macOS
set -a; source .env; set +a; mvn spring-boot:run -Dspring-boot.run.profiles=h2
# Windows PowerShell
Get-Content .env | % { if ($_ -match '^(\w+)=(.*)$') { [Environment]::SetEnvironmentVariable($matches[1], $matches[2]) } }; mvn spring-boot:run "-Dspring-boot.run.profiles=h2"
```
En la consola debe aparecer `Pagos: Stripe en MODO DE PRUEBA.` Por seguridad, si pones una llave `sk_live_` el sistema
la ignora y usa la simulación.

## 6. Tarjetas de prueba oficiales
Usa **cualquier fecha futura** (por ejemplo 12/34), **cualquier CVC** de 3 dígitos y cualquier código postal.

| Número | Resultado |
|---|---|
| `4242 4242 4242 4242` | Pago aprobado (Visa) |
| `5555 5555 5555 4444` | Pago aprobado (Mastercard) |
| `4000 0000 0000 0002` | Rechazada (rechazo genérico) |
| `4000 0000 0000 9995` | Rechazada (fondos insuficientes) |
| `4000 0000 0000 0069` | Rechazada (tarjeta vencida) |
| `4000 0000 0000 0127` | Rechazada (CVC incorrecto) |

## 7. Qué pasa en cada paso
1. **Cotización:** el huésped elige fechas, sucursal y habitación; el sistema calcula noches, subtotal, **IVA 16 % + ISH 3 %** y total.
2. **Retención:** al dar clic en **«Reservar y pagar»** la reservación queda *Pendiente de pago* y la habitación se
   **bloquea 15 minutos** (`RETENCION_MINUTOS`): nadie más puede reservarla en esas fechas (sin overbooking).
3. **Checkout:** se crea un PaymentIntent por el total en MXN y se muestra el formulario de Stripe con cuenta regresiva.
4. **Confirmación automática:** al aprobarse el cobro el **servidor consulta a Stripe** (`status = succeeded`; no confía
   en el navegador), la reservación pasa a **Confirmada**, se genera un **código de confirmación único** (`HP-XXXXXXXX`)
   y se muestra el **recibo digital**.
5. **Rechazo:** se muestra el motivo en español y **se libera la habitación** de inmediato (estado *Pago rechazado*).
   Si el tiempo de retención termina, la reservación pasa a *Expirada* y también se libera.
6. **Cancelación:** si el huésped (antes del día de llegada) o el administrador cancelan una reservación pagada en
   línea, se hace el **reembolso** automático en Stripe.

En el Dashboard de Stripe → **Pagos (Payments)** verás cada cobro de prueba con su folio en *Metadatos*.

## 8. (Opcional) Webhook con la CLI de Stripe
El webhook es un respaldo oficial: si el navegador se cierra justo después de pagar, Stripe avisa al servidor.
```bash
stripe login
stripe listen --forward-to localhost:9090/api/pagos/webhook
```
Copia el `whsec_...` que imprime en `STRIPE_WEBHOOK_SECRET` y reinicia el backend. El servidor verifica la firma
`Stripe-Signature` (HMAC-SHA256) y procesa `payment_intent.succeeded` y `payment_intent.payment_failed`.
