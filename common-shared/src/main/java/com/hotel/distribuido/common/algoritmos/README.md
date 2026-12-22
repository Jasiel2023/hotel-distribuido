# Algoritmos distribuidos

Colocar aqui los algoritmos reutilizables de sincronizacion de relojes,
exclusion mutua, eleccion de lider y generales bizantinos.

Reglas para los algoritmos compartidos:

- No depender de clases de un microservicio concreto.
- Mantener interfaces y DTOs serializables y documentados.
- Agregar pruebas unitarias para cada algoritmo.
- Evitar guardar estado global estatico; el estado debe pertenecer a una instancia.
