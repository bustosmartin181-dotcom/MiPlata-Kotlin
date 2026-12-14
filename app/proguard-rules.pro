# Reglas de R8 para Mi plata.
# El código propio se deja ENTERO y con sus nombres: así no se rompe nada que se busque por nombre
# (widgets, avisos, servicios, acciones de Glance) y los errores se leen igual que antes.
# R8 igual achica las librerías (Compose, íconos, OkHttp, ML Kit), que es donde está casi todo el peso.
-keep class com.miplata.kotlin.** { <init>(...); *; }
-dontobfuscate

# OkHttp avisa por clases opcionales que no usamos (otras plataformas de TLS)
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
