# Hotel distribuido

Proyecto de reservas basado en microservicios Spring Boot:

- `api-gateway`: punto de entrada y futura autenticacion.
- `usuario-servicio`: usuarios y credenciales.
- `habitacion-servicio`: inventario y disponibilidad de habitaciones.
- `reserva-servicio`: reservas y coordinacion distribuida.
- `common-shared`: algoritmos distribuidos, contratos y DTOs reutilizables.

## Requisitos

- Java 21
- Docker y Docker Compose

## Inicio local

1. Levantar la infraestructura:

```bash
docker compose up -d
```

2. Compilar todos los modulos desde la raiz. Si no hay Maven instalado, usar el wrapper que ya viene en un servicio:

```bash
./usuario-servicio/mvnw -f pom.xml clean verify
```

3. Ejecutar cada aplicacion desde su IDE o con `java -jar` usando los JAR generados.

Para levantar tambien las aplicaciones y el frontend dentro de Docker:

```bash
docker compose up --build
```

El frontend queda disponible en `http://localhost:3000` y publica las llamadas `/api` a traves del gateway.

## Puertos

| Componente | Puerto |
| --- | ---: |
| Frontend | 3000 |
| API Gateway | 8080 |
| Usuario | 8081 |
| Habitacion | 8082 |
| Reserva | 8083 |
| PostgreSQL usuarios | 5433 |
| PostgreSQL habitaciones | 5434 |
| PostgreSQL reservas | 5435 |
| Redis | 6379 |
| RabbitMQ AMQP | 5672 |
| RabbitMQ Management | 15672 |

Las propiedades admiten variables de entorno para cambiar puertos, URLs y credenciales sin modificar el codigo.

## Reglas de `common-shared`

- Los algoritmos deben ser independientes de un microservicio concreto.
- El estado debe vivir en instancias, no en variables estaticas globales.
- Cada algoritmo debe incluir pruebas unitarias y documentar sus supuestos.
- Los DTOs compartidos deben ser contratos pequenos y versionables.
- No colocar entidades JPA ni repositorios de un servicio en esta libreria.

## Pendientes funcionales

La base de compilacion e infraestructura esta lista, pero aun deben implementarse por los equipos:

- autenticacion y autorizacion real en el gateway, idealmente con JWT y validacion en los servicios;
- endpoints, entidades, repositorios y migraciones de cada dominio;
- topologia y contratos de eventos RabbitMQ;
- uso concreto de Redis, con TTL y politica de invalidacion;
- integracion de los algoritmos de sincronizacion, exclusion mutua, eleccion de lider y tolerancia bizantina;
- pruebas de concurrencia, fallos de nodos, idempotencia y observabilidad.

El `docker-compose.yml` permite levantar infraestructura, microservicios y frontend. Para desarrollo rapido tambien es posible levantar solo la infraestructura y ejecutar los microservicios desde el IDE.
