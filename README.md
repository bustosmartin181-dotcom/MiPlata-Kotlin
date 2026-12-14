# Mi plata (Kotlin)

App Android nativa para administrar el dinero día a día.
Versión nueva de "Mi plata", hecha desde cero en Kotlin + Jetpack Compose.

## Qué hace
- Reparte la plata del período en un monto por día.
- Lo que sobra hoy pasa a mañana; si te pasás, se descuenta mañana.
- Fondo de ahorro con rendimiento estimado (tasa de Mercado Pago).
- Gastos importantes, entradas y "Me deben".
- Widget y ventanita para anotar gastos sin abrir la app.
- Importa la copia de seguridad (JSON) de la versión anterior.

## También tiene
- Temas (claro/oscuro, colores, Argentina), copia automática, exportar a Excel y PDF, resumen para compartir.
- Recordatorio diario, ocultar montos, cierre nocturno con 14 copias internas, modo demo, novedades.
- IPC cada 6 meses, cuotas, "Pagar al cobrar" con Mercado Pago, bienvenida para empezar de cero.

## Cómo se compila
El APK se arma solo con GitHub Actions al subir cambios a `main` (antes corren todas las pruebas).
Se descarga desde **Releases** (`Mi plata 10.0.N`) o desde **Actions** → última ejecución → **Artifacts** → `MiPlata-APK`.
Siempre se firma con la misma clave (guardada en los secretos del repo `MIPLATA_KEYSTORE` y `MIPLATA_CLAVE`), así cada versión se instala encima de la anterior.

## Cómo se comprueban las cuentas
El motor (`app/src/main/java/com/miplata/kotlin/nucleo/`) es una traducción fiel del núcleo de Mi plata v9.9.36.
`herramientas/generar_casos.js` corre el `index.html` original sobre miles de situaciones y guarda los resultados;
la prueba `NucleoContraOriginalTest` exige que Kotlin dé exactamente lo mismo. Se corre sola antes de cada APK.

## Estado
- ✅ Etapa 1: motor de cálculo verificado (1.552 casos inventados + copias reales, todos iguales al original).
- ✅ Etapa 2: diseño Renovado — Hoy, ventanita para anotar (gasto, entrada, me lo devuelven, dictado por voz), Días, Plan (tildar pagados) y copias de seguridad.
- ✅ Etapa 3a: Plan completo — agregar/editar/quitar gastos importantes (se repite, monto variable, cuotas, monto del próximo período, alias de MP), ingresos, fechas del período, gastos para el próximo período y **empezar período nuevo** (verificado contra el original con 300 casos).
- ✅ Etapa 3b: fondo de ahorro (activar, sacar plata, "Para pasar a tu reserva", "Ya lo pasé"), aviso nocturno con el monto real del momento, rendimientos de Mercado Pago, cuentas con diferencia y recomposiciones.
- ✅ Etapa 3c: metas, objetivo por día (con escenarios), recalibrar, lista "Me deben" y PIN (compatible con el de Mi plata).
- ✅ Etapa 4: widget "Mi plata · Hoy" (lo que queda hoy, barrita, mañana, fondo; botones + y micrófono) y ventanita para anotar sobre la pantalla de inicio, que guarda directo. Se actualiza al anotar y a la medianoche.

## Lo que se sumó después
- **Mi sueldo**: diagrama del mes, cuánto vas a cobrar, recibos, escalas salariales, aguinaldo estimado, vacaciones y días de enfermedad.
- **Mi horario**: lee la foto de la planilla de horarios en el teléfono, sin internet.
- **Reajuste con MP**: lee capturas de Mercado Pago (saldo, reservas, actividad, cuotas) y propone cómo dejar las cuentas iguales.
- **Plata que te entra**: lee las notificaciones de Mercado Pago y anota las entradas, con Deshacer.
- **Taller**: pedidos de comida de los compañeros, compras por negocio, cobros por persona y pago con Mercado Pago.
- **Vacaciones**: viaje por pasos (ruta, nafta, peajes, paradas), búsqueda de alojamiento y estimación de gastos con IA.
- **Mis planes**: planes con simulador, grupos y plata guardada en otra cuenta.
- **Fin de mes** y **Repartir lo que me sobra**: cómo se reparte lo que queda al final del período.
- **IA (Gemini)**: chat escrito y charla por voz con tus datos. Si Google cambia los modelos, la app pregunta cuáles hay y sigue andando.
- **Mis precios** y botón a la app web **Súper de casa** (la lista del súper se mudó ahí).

Autor: Martín Bustos
