# sky-take-out · Food Delivery Backend

> Spring Boot food-delivery platform with an admin console and a WeChat mini-program client — employee, dish, set-meal, order, cart and statistics modules, plus a written review of every module.

![Java](https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7-brightgreen?logo=springboot&logoColor=white)
![MyBatis](https://img.shields.io/badge/MyBatis-mapper-blue)
![Redis](https://img.shields.io/badge/Redis-cache-DC382D?logo=redis&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white)

---

## What this is

The backend of a two-sided delivery business: staff manage the shop from an admin console, customers order from a mini-program. Built as a structured study of a production-shaped Spring Boot codebase, then extended with module-level review notes.

Companion repositories: [sky-vue](https://github.com/zhugela/sky-vue) (admin console) · [sky-mini](https://github.com/zhugela/sky-mini) (mini-program).

## Modules

| Module | Highlights |
|---|---|
| Employee | login, CRUD, enable/disable, password hashing |
| Category / Dish | category management, dish CRUD, flavour options, on/off shelf |
| Set meal | set meals with dish association |
| Upload | file upload to object storage, serving static assets |
| Order | place, pay, accept, reject, deliver, complete; state machine guarded transitions |
| Cart | cart persistence and recalculation |
| Statistics | turnover, order counts, top-selling dishes, user growth |
| WeChat login | code-to-openid exchange, JWT issuance |

## Design notes

- **JWT in an interceptor.** Every admin request carries a token; `JwtTokenAdminInterceptor` validates it and puts the employee id into a thread-local context, so controllers never parse tokens themselves.
- **Redis for volatile state.** Shop status and dish cache sit in Redis so that hot reads do not hit MySQL.
- **Public id in responses.** Entities use surrogate ids internally; a separate `publicId` is generated for message-driven flows so database ids never leak to the client.
- **Aspect-based auto-fill.** `@AutoFill` fills `createTime` / `updateTime` in one place instead of in every service.
- **Documented, not just written.** Each module has a review note covering *why* the code looks the way it does, plus a list of defects found and improvements made.

## Stack

| Layer | Choice |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 2.7, Spring MVC |
| Persistence | MyBatis + MySQL 8 |
| Cache | Redis |
| Auth | JWT |
| Build | Maven multi-module (`sky-common` · `sky-pojo` · `sky-server`) |

## Quick start

```bash
mysql -u root -p < sql/init.sql
# edit sky-server/src/main/resources/application-dev.yml (database, redis, jwt secret)
mvn clean package -DskipTests
java -jar sky-server/target/sky-server-*.jar
```

## Structure

```
sky-common/   constants, exceptions, JWT, utilities
sky-pojo/     entity · dto · vo
sky-server/   controller · service · mapper · config · interceptor
01-苍穹外卖深度复盘/   per-module review notes (defects, fixes, takeaways)
```

## Status

Course-derived project used as a deliberate codebase-reading exercise; the review notes under `01-苍穹外卖深度复盘/` are the part with the most original work.
