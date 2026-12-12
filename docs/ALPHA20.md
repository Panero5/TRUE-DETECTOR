# Alpha 20 — autenticidad digital

Decisión 2026-12-12: retirar detección de mentiras e inferencias de veracidad personal. Conservar transcripción como herramienta secundaria.

## Implementación por etapas
1. Retirar indicadores de mentira y textos asociados en todos los idiomas. Conservar importación y transcripción.
2. Analizar audio para indicios de síntesis/clonación, con resultado indeterminado cuando no exista evidencia suficiente.
3. Analizar imágenes: procedencia, metadatos, indicios de retoque y generación sintética. La ausencia de metadatos no demuestra manipulación.
4. Investigar vídeo: continuidad, procedencia y señales de síntesis audiovisual.

## Restricciones
Sin servicios de pago, sin envío de archivos a terceros, sin publicación antes de validar. No presentar heurísticas como detectores fiables de IA. Evaluar falsos positivos y negativos con ejemplos auténticos, sintéticos, comprimidos y editados. Mostrar limitaciones y evidencia; no afirmar certeza. Mantener ES/EN/DE/FR mientras no se decida lo contrario.

## Validación
Preservar main, Beta 27 y Beta 28. Mantener importación WhatsApp y galería, scroll y transcripción con pantalla apagada. Identidad de instalación independiente. Compilación y pruebas de dispositivo antes de distribuir. Consultar docs/VALIDATION.md para el estado heredado.

Estado inicial: alcance documentado; detectores nuevos aún no implementados ni validados.
