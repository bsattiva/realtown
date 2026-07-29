.PHONY: build up down logs clean test

build:
	mvn clean package -DskipTests
	docker compose build

up:
	mvn clean package -DskipTests
	docker compose up -d --build

down:
	docker compose down

logs:
	docker compose logs -f

test:
	mvn test

clean:
	docker compose down -v
