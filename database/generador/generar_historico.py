#!/usr/bin/env python3
"""
Generador del set de datos históricos de Hotel Paraíso (2020-01-01 → 2026-09-30).

Produce EXACTAMENTE 2,000 reservaciones históricas, deterministas (semilla fija), sin traslapes por habitación y
coherentes con las reglas de negocio del sistema (tarifa × noches + IVA 16 % + ISH 3 %, estados válidos, fechas
de registro / check-in / check-out). Se usan para alimentar los reportes del Gerente y entrenar el modelo de
segmentación de clientes (K-Means).

Salidas:
  backend/src/main/resources/historico/reservaciones_2020_2026.csv   (lo carga el backend al arrancar)
  database/datos_historicos.sql                                       (carga alternativa directa en MySQL)

Uso:
  python3 database/generador/generar_historico.py

La columna `perfil_simulado` es la "verdad oculta" con la que se generó cada cliente. El modelo de Machine Learning
NO la usa: sirve solo para evaluar qué tan bien recupera los perfiles (pureza de los clusters).
"""
import csv
import math
import random
import sys
import unicodedata
from datetime import date, datetime, time, timedelta
from pathlib import Path

SEMILLA = 2026
TOTAL = 2000
INICIO = date(2020, 1, 1)
FIN = date(2026, 9, 30)          # la última salida posible (después empiezan los datos de demostración)
PUESTA_EN_MARCHA = date(2025, 8, 1)  # simulación: desde aquí el registro de llegada es digital (menor espera)
IVA, ISH = 0.16, 0.03

RAIZ = Path(__file__).resolve().parents[2]
CSV_SALIDA = RAIZ / "backend/src/main/resources/historico/reservaciones_2020_2026.csv"
SQL_SALIDA = RAIZ / "database/datos_historicos.sql"

# Habitaciones de los datos de ejemplo (DatosDemo.java): (hotel, número, tipo, capacidad, tarifa actual)
HABITACIONES = [
    ("Hotel Paraíso", "101", "Sencilla", 1, 850),
    ("Hotel Paraíso", "102", "Doble", 2, 1250),
    ("Hotel Paraíso", "201", "Doble", 2, 1250),
    ("Hotel Paraíso", "202", "Familiar", 4, 1800),
    ("Hotel Paraíso", "301", "Suite", 3, 3400),
    ("Hotel Paraíso Ejecutivo", "101", "Sencilla", 1, 850),
    ("Hotel Paraíso Ejecutivo", "102", "Doble", 2, 1250),
    ("Hotel Paraíso Ejecutivo", "501", "Suite", 3, 2900),
    ("Hotel Paraíso Ejecutivo", "502", "Suite", 3, 2900),
]
PARAISO, EJECUTIVO = "Hotel Paraíso", "Hotel Paraíso Ejecutivo"

NOMBRES_F = ["María", "Guadalupe", "Fernanda", "Sofía", "Valeria", "Camila", "Daniela", "Andrea", "Regina", "Ximena",
             "Paola", "Natalia", "Mariana", "Gabriela", "Alejandra", "Lucía", "Renata", "Montserrat", "Diana", "Karla",
             "Elena", "Adriana", "Claudia", "Verónica", "Patricia", "Rosa", "Itzel", "Jimena", "Abril", "Fátima"]
NOMBRES_M = ["José", "Juan", "Luis", "Carlos", "Jorge", "Miguel", "Alejandro", "Fernando", "Ricardo", "Eduardo",
             "Roberto", "Daniel", "Arturo", "Javier", "Sergio", "Óscar", "Raúl", "Héctor", "Emilio", "Diego",
             "Santiago", "Mateo", "Rodrigo", "Andrés", "Iván", "Gerardo", "Hugo", "Tomás", "Ulises", "Rafael"]
APELLIDOS = ["Hernández", "García", "Martínez", "López", "González", "Pérez", "Rodríguez", "Sánchez", "Ramírez", "Cruz",
             "Flores", "Gómez", "Morales", "Vázquez", "Reyes", "Jiménez", "Torres", "Díaz", "Gutiérrez", "Ruiz",
             "Mendoza", "Aguilar", "Ortiz", "Moreno", "Castillo", "Romero", "Álvarez", "Méndez", "Chávez", "Rivera",
             "Juárez", "Ramos", "Domínguez", "Herrera", "Medina", "Castro", "Vargas", "Guzmán", "Velázquez", "Salazar"]
DOMINIOS_PERSONALES = ["gmail.com", "hotmail.com", "outlook.com", "yahoo.com.mx", "icloud.com", "live.com.mx"]
# Empresas ficticias (convenios corporativos)
EMPRESAS = ["altamira-consultores.mx", "logistica-bajio.com.mx", "grupo-orion.mx", "ingenieria-tolteca.com",
            "farmaceutica-nova.mx", "constructora-meridiano.com.mx", "tecnologias-quetzal.mx", "auditores-cardinal.mx",
            "aceros-del-norte.com.mx", "agroindustrias-sierra.mx", "seguros-pacifico.com.mx", "energia-solaria.mx"]
LADAS = ["55", "722", "744", "81", "33", "442", "477", "222", "999", "614"]

# Perfiles ocultos (la "verdad" de la simulación). n_clientes × estancias ≈ reservaciones por perfil.
PERFILES = {
    "Corporativo":   dict(clientes=70,  estancias=(5, 11)),
    "Frecuente":     dict(clientes=52,  estancias=(4, 8)),
    "Alta gama":     dict(clientes=62,  estancias=(2, 3)),
    "Familia":       dict(clientes=95,  estancias=(1, 2)),
    "Ocasional":     dict(clientes=None, estancias=(1, 2)),  # completa hasta 2,000
}

rnd = random.Random(SEMILLA)


# ----------------------------------------------------------------------------- utilidades

def sin_acentos(s):
    return "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn")


def redondear10(x):
    return int(round(x / 10.0)) * 10


def semana_santa(anio):
    """Domingo de Pascua (algoritmo anónimo gregoriano) → periodo de Semana Santa y Pascua (14 días)."""
    a, b, c = anio % 19, anio // 100, anio % 100
    d, e = b // 4, b % 4
    f = (b + 8) // 25
    g = (b - f + 1) // 3
    h = (19 * a + b - d - g + 15) % 30
    i, k = c // 4, c % 4
    l = (32 + 2 * e + 2 * i - h - k) % 7
    m = (a + 11 * h + 22 * l) // 451
    mes = (h + l - 7 * m + 114) // 31
    dia = ((h + l - 7 * m + 114) % 31) + 1
    pascua = date(anio, mes, dia)
    return pascua - timedelta(days=7), pascua + timedelta(days=7)


def temporada_alta(d):
    ini, fin = semana_santa(d.year)
    return d.month in (7, 8) or (d.month == 12 and d.day >= 15) or (d.month == 1 and d.day <= 6) or ini <= d <= fin


def demanda(d):
    """Factor de demanda: caída por la pandemia (2020-2021) y recuperación gradual."""
    if d < date(2020, 3, 20):
        return 1.0
    if d < date(2020, 7, 1):
        return 0.08
    if d < date(2021, 1, 1):
        return 0.35
    if d < date(2021, 7, 1):
        return 0.55
    if d < date(2022, 1, 1):
        return 0.75
    return min(1.25, 0.85 + 0.07 * (d.year - 2022))


def tarifa(hab, d, perfil):
    """Tarifa histórica: precio actual deflactado ~4.5 % anual + temporada alta en Acapulco + convenio corporativo."""
    hotel, _, _, _, base = hab
    anios = (date(2026, 7, 1) - d).days / 365.25
    precio = base / (1.045 ** max(0.0, anios))
    if hotel == PARAISO and temporada_alta(d):
        precio *= 1.18
    if hotel == EJECUTIVO and d.weekday() < 4:
        precio *= 1.05
    if perfil == "Corporativo":
        precio *= 0.90
    return redondear10(precio)


def fecha_aleatoria(desde, hasta):
    return desde + timedelta(days=rnd.randrange((hasta - desde).days + 1))


def fecha_con_demanda(desde, hasta, filtro=None, intentos=400):
    for _ in range(intentos):
        d = fecha_aleatoria(desde, hasta)
        if rnd.random() <= demanda(d) / 1.25 and (filtro is None or filtro(d)):
            return d
    return None


# ----------------------------------------------------------------------------- clientes

usados = set()


def nuevo_cliente(perfil):
    while True:
        mujer = rnd.random() < 0.5
        nombre = rnd.choice(NOMBRES_F if mujer else NOMBRES_M)
        ap1, ap2 = rnd.sample(APELLIDOS, 2)
        base = f"{sin_acentos(nombre).lower()}.{sin_acentos(ap1).lower()}".replace(" ", "")
        if perfil == "Corporativo":
            dominio = rnd.choice(EMPRESAS)
        else:
            dominio = rnd.choice(DOMINIOS_PERSONALES)
        sufijo = "" if rnd.random() < 0.5 else str(rnd.randint(1, 99))
        correo = f"{base}{sufijo}@{dominio}"
        if correo in usados:
            continue
        usados.add(correo)
        telefono = rnd.choice(LADAS) + "".join(str(rnd.randint(0, 9)) for _ in range(10 - 2))
        telefono = telefono[:10]
        return dict(nombre=f"{nombre} {ap1} {ap2}", correo=correo, telefono=telefono, perfil=perfil,
                    hotel_preferido=EJECUTIVO if perfil == "Corporativo" else rnd.choice([PARAISO, PARAISO, EJECUTIVO]))


# ----------------------------------------------------------------------------- reglas por perfil

def plan_estancia(cliente):
    """Devuelve (entrada, noches, huespedes, tipos_aceptables, hotel, anticipacion, origen, prob_cancelar)."""
    p = cliente["perfil"]
    if p == "Corporativo":
        entrada = fecha_con_demanda(INICIO, FIN - timedelta(days=4), lambda d: d.weekday() in (0, 1, 2))
        noches = rnd.choice([1, 2, 2, 3, 3, 4])
        huespedes = 1
        tipos = ["Sencilla", "Doble"]
        hotel = EJECUTIVO if rnd.random() < 0.88 else PARAISO
        anticipacion = rnd.randint(1, 9)
        origen = rnd.choices(["Manual", "Asistente IA", "Recepción"], [0.55, 0.30, 0.15])[0]
        cancelar = 0.05
    elif p == "Frecuente":
        entrada = fecha_con_demanda(INICIO, FIN - timedelta(days=5), lambda d: d.weekday() in (3, 4, 5))
        noches = rnd.choice([2, 2, 3, 3, 4])
        huespedes = 2
        tipos = ["Doble"]
        hotel = cliente["hotel_preferido"]
        anticipacion = rnd.randint(6, 30)
        origen = rnd.choices(["Manual", "Asistente IA", "Recepción"], [0.60, 0.30, 0.10])[0]
        cancelar = 0.07
    elif p == "Alta gama":
        entrada = fecha_con_demanda(INICIO, FIN - timedelta(days=7),
                                    lambda d: temporada_alta(d) or d.weekday() in (3, 4))
        noches = rnd.choice([3, 4, 4, 5, 6])
        huespedes = 2
        tipos = ["Suite"]
        hotel = rnd.choice([PARAISO, PARAISO, EJECUTIVO])
        anticipacion = rnd.randint(18, 70)
        origen = rnd.choices(["Manual", "Asistente IA"], [0.65, 0.35])[0]
        cancelar = 0.10
    elif p == "Familia":
        entrada = fecha_con_demanda(INICIO, FIN - timedelta(days=8), temporada_alta)
        noches = rnd.choice([3, 4, 4, 5, 6])
        huespedes = rnd.choice([3, 4, 4])
        tipos = ["Familiar"] if huespedes == 4 else ["Familiar", "Suite"]
        hotel = PARAISO
        anticipacion = rnd.randint(25, 95)
        origen = rnd.choices(["Manual", "Asistente IA", "Recepción"], [0.70, 0.20, 0.10])[0]
        cancelar = 0.12
    else:  # Ocasional
        entrada = fecha_con_demanda(INICIO, FIN - timedelta(days=3))
        noches = rnd.choice([1, 1, 1, 2, 2])
        huespedes = rnd.choice([1, 1, 2])
        tipos = ["Sencilla", "Doble"] if huespedes == 1 else ["Doble"]
        hotel = rnd.choice([PARAISO, EJECUTIVO])
        anticipacion = rnd.choice([0, 0, 0, 1, 2, 3])
        origen = rnd.choices(["Recepción", "Manual", "Asistente IA"], [0.62, 0.28, 0.10])[0]
        cancelar = 0.14
    if origen == "Recepción":
        anticipacion = 0  # llegó sin reservar (walk-in)
    return entrada, noches, huespedes, tipos, hotel, anticipacion, origen, cancelar


# ----------------------------------------------------------------------------- asignación sin traslapes

ocupacion = {h: set() for h in HABITACIONES}  # noches ocupadas por habitación


def libre(hab, entrada, noches):
    noches_set = {entrada + timedelta(days=i) for i in range(noches)}
    return not (noches_set & ocupacion[hab]), noches_set


def asignar(cliente):
    for _ in range(60):
        entrada, noches, huespedes, tipos, hotel, anticipacion, origen, cancelar = plan_estancia(cliente)
        if entrada is None:
            continue
        candidatas = [h for h in HABITACIONES if h[2] in tipos and h[3] >= huespedes]
        preferidas = [h for h in candidatas if h[0] == hotel] + [h for h in candidatas if h[0] != hotel]
        for desplazamiento in (0, 1, -1, 2, -2, 3, 7, -7):
            e = entrada + timedelta(days=desplazamiento)
            if e < INICIO or e + timedelta(days=noches) > FIN:
                continue
            for hab in preferidas:
                ok, noches_set = libre(hab, e, noches)
                if ok:
                    ocupacion[hab] |= noches_set
                    return hab, e, noches, huespedes, anticipacion, origen, cancelar
    return None


# ----------------------------------------------------------------------------- generación

def hora(h1, h2):
    minutos = rnd.randint(h1 * 60, h2 * 60)
    return time(minutos // 60, minutos % 60)


def generar():
    clientes = []
    for perfil, conf in PERFILES.items():
        if conf["clientes"] is None:
            continue
        for _ in range(conf["clientes"]):
            c = nuevo_cliente(perfil)
            c["n"] = rnd.randint(*conf["estancias"])
            clientes.append(c)
    restantes = TOTAL - sum(c["n"] for c in clientes)
    while restantes > 0:
        c = nuevo_cliente("Ocasional")
        c["n"] = min(restantes, 1 if rnd.random() < 0.82 else 2)
        restantes -= c["n"]
        clientes.append(c)

    filas = []
    for c in clientes:
        for _ in range(c["n"]):
            r = asignar(c)
            if r is None:
                raise SystemExit(f"No se pudo colocar una estancia de {c['perfil']}: aumente la capacidad.")
            hab, entrada, noches, huespedes, anticipacion, origen, prob_cancelar = r
            if origen == "Asistente IA" and entrada < date(2024, 1, 1):
                origen = "Manual"  # el asistente de IA se incorporó en 2024
            salida = entrada + timedelta(days=noches)
            precio = tarifa(hab, entrada, c["perfil"])
            subtotal = precio * noches
            impuestos = round(subtotal * (IVA + ISH), 2)
            total = round(subtotal + impuestos, 2)
            cancelada = origen != "Recepción" and rnd.random() < prob_cancelar

            if origen == "Recepción":
                registro = datetime.combine(entrada, hora(12, 21))
                if entrada < PUESTA_EN_MARCHA:
                    espera = int(min(60, max(8, rnd.gauss(24, 8))))
                else:
                    espera = int(min(20, max(2, rnd.gauss(7, 3))))
            else:
                registro = datetime.combine(entrada - timedelta(days=anticipacion), hora(8, 23))
                espera = None
            confirmacion = registro + timedelta(minutes=espera if espera else rnd.randint(2, 9))
            check_in = check_out = cancelacion = None
            if cancelada:
                dias = max(1, (entrada - registro.date()).days)
                cancelacion = registro + timedelta(days=rnd.randint(0, dias - 1), hours=rnd.randint(1, 8))
                estado = "Cancelada"
            else:
                estado = "Finalizada"
                check_in = confirmacion if origen == "Recepción" else datetime.combine(entrada, hora(14, 21))
                check_out = datetime.combine(salida, hora(9, 12))
            filas.append(dict(
                hotel=hab[0], habitacion=hab[1], tipo=hab[2], nombre=c["nombre"], correo=c["correo"],
                telefono=c["telefono"], huespedes=huespedes, fecha_entrada=entrada.isoformat(),
                fecha_salida=salida.isoformat(), noches=noches, precio_noche=f"{precio:.2f}",
                subtotal=f"{subtotal:.2f}", impuestos=f"{impuestos:.2f}", total=f"{total:.2f}", estado=estado,
                origen=origen, fecha_registro=registro.isoformat(timespec="minutes"),
                fecha_confirmacion=confirmacion.isoformat(timespec="minutes"),
                fecha_check_in=check_in.isoformat(timespec="minutes") if check_in else "",
                fecha_check_out=check_out.isoformat(timespec="minutes") if check_out else "",
                fecha_cancelacion=cancelacion.isoformat(timespec="minutes") if cancelacion else "",
                minutos_espera_recepcion=espera if espera is not None else "",
                perfil_simulado=c["perfil"]))

    filas.sort(key=lambda f: (f["fecha_registro"], f["correo"]))
    for i, f in enumerate(filas, start=1):
        f["folio"] = f"HIS-{i:06d}"
        f["codigo_confirmacion"] = f"HP-H{i:07d}"
    assert len(filas) == TOTAL, len(filas)
    return filas


COLUMNAS = ["folio", "codigo_confirmacion", "hotel", "habitacion", "tipo", "nombre", "correo", "telefono", "huespedes",
            "fecha_entrada", "fecha_salida", "noches", "precio_noche", "subtotal", "impuestos", "total", "estado",
            "origen", "fecha_registro", "fecha_confirmacion", "fecha_check_in", "fecha_check_out", "fecha_cancelacion",
            "minutos_espera_recepcion", "perfil_simulado"]


def escribir_csv(filas):
    CSV_SALIDA.parent.mkdir(parents=True, exist_ok=True)
    with CSV_SALIDA.open("w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=COLUMNAS)
        w.writeheader()
        w.writerows(filas)


def sql_texto(v):
    return "NULL" if v in ("", None) else "'" + str(v).replace("'", "''") + "'"


def escribir_sql(filas):
    lineas = [
        "-- =====================================================================================",
        "-- Hotel Paraíso · 2,000 reservaciones históricas simuladas (2020-01-01 a 2026-09-30)",
        "-- Generado por database/generador/generar_historico.py (semilla fija: siempre el mismo resultado).",
        "-- Requiere los hoteles y habitaciones de los datos de ejemplo (Hotel Paraíso y Hotel Paraíso Ejecutivo).",
        "-- El backend ya carga estos datos solo (app.cargar-datos-historicos=true); este script es la alternativa",
        "-- para cargarlos directamente en MySQL. Es idempotente: no duplica folios existentes.",
        "-- =====================================================================================",
        "USE hoteles_db;",
        "",
    ]
    for f in filas:
        lineas.append(
            "INSERT INTO reservacion (folio, codigo_confirmacion, id_habitacion, nombre_huesped, correo_huesped, "
            "telefono_huesped, huespedes, fecha_entrada, fecha_salida, noches, precio_noche, subtotal, impuestos, total, "
            "estado, origen, notas, fecha_registro, fecha_confirmacion, fecha_check_in, fecha_check_out, fecha_cancelacion) "
            f"SELECT {sql_texto(f['folio'])}, {sql_texto(f['codigo_confirmacion'])}, ha.id_habitacion, {sql_texto(f['nombre'])}, "
            f"{sql_texto(f['correo'])}, {sql_texto(f['telefono'])}, {f['huespedes']}, {sql_texto(f['fecha_entrada'])}, "
            f"{sql_texto(f['fecha_salida'])}, {f['noches']}, {f['precio_noche']}, {f['subtotal']}, {f['impuestos']}, {f['total']}, "
            f"{sql_texto(f['estado'])}, {sql_texto(f['origen'])}, 'Histórico simulado', {sql_texto(f['fecha_registro'])}, "
            f"{sql_texto(f['fecha_confirmacion'])}, {sql_texto(f['fecha_check_in'])}, {sql_texto(f['fecha_check_out'])}, "
            f"{sql_texto(f['fecha_cancelacion'])} "
            "FROM habitacion ha JOIN hotel h ON h.id_hotel = ha.id_hotel "
            f"WHERE h.nombre = {sql_texto(f['hotel'])} AND ha.numero = {sql_texto(f['habitacion'])} "
            f"AND NOT EXISTS (SELECT 1 FROM reservacion x WHERE x.folio = {sql_texto(f['folio'])});")
    lineas.append("")
    lineas.append("-- Registros de llegada (recepción) de los huéspedes que llegaron sin reservación")
    for f in filas:
        if f["origen"] != "Recepción":
            continue
        codigo = "LLG-H" + f["folio"][4:]
        lineas.append(
            "INSERT INTO registro_huesped (codigo, id_reservacion, id_habitacion, id_hotel, nombre_huesped, correo_huesped, "
            "telefono_huesped, huespedes, noches, tipo_solicitado, estado, origen, fecha_registro, fecha_pago, "
            "fecha_asignacion, fecha_check_in, fecha_check_out, metodo_pago, monto_pagado, limite_pago, notas) "
            f"SELECT {sql_texto(codigo)}, r.id_reservacion, r.id_habitacion, ha.id_hotel, r.nombre_huesped, r.correo_huesped, "
            "r.telefono_huesped, r.huespedes, r.noches, t.nombre, 'Finalizado', 'RECEPCION', r.fecha_registro, "
            "r.fecha_confirmacion, r.fecha_confirmacion, r.fecha_check_in, r.fecha_check_out, 'Efectivo', r.total, "
            "DATE_ADD(r.fecha_registro, INTERVAL 6 HOUR), 'Histórico simulado' "
            "FROM reservacion r JOIN habitacion ha ON ha.id_habitacion = r.id_habitacion "
            "JOIN tipo_habitacion t ON t.id_tipo = ha.id_tipo "
            f"WHERE r.folio = {sql_texto(f['folio'])} "
            f"AND NOT EXISTS (SELECT 1 FROM registro_huesped x WHERE x.codigo = {sql_texto(codigo)});")
    SQL_SALIDA.write_text("\n".join(lineas) + "\n", encoding="utf-8")


def resumen(filas):
    from collections import Counter
    print(f"Reservaciones: {len(filas)}  ·  clientes: {len({f['correo'] for f in filas})}")
    print("Por perfil:", dict(Counter(f["perfil_simulado"] for f in filas)))
    print("Por estado:", dict(Counter(f["estado"] for f in filas)))
    print("Por origen:", dict(Counter(f["origen"] for f in filas)))
    print("Por año:", dict(sorted(Counter(f["fecha_entrada"][:4] for f in filas).items())))
    print("Por hotel:", dict(Counter(f["hotel"] for f in filas)))


if __name__ == "__main__":
    filas = generar()
    escribir_csv(filas)
    escribir_sql(filas)
    resumen(filas)
    print(f"CSV → {CSV_SALIDA.relative_to(RAIZ)}\nSQL → {SQL_SALIDA.relative_to(RAIZ)}")
