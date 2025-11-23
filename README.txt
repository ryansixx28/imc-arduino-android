IMC-BT-Android (sample)
=======================

- Android 12+ compatible (Bluetooth permissions)
- Empareja el HC-05/HC-06 en Ajustes (PIN 1234 o 0000)
- Botón "Conectar a Arduino" abre diálogo de emparejados
- "Calcular IMC" muestra IMC y estado
- "Enviar estado a Arduino" envía 'A'/'N'/'S' por SPP

Arduíno:
- LEDs en pines 5 (amarillo), 6 (verde), 7 (rojo)
- SoftwareSerial en 10 (RX Arduino) y 11 (TX Arduino)
- Divisor de voltaje para 11 -> RX del BT