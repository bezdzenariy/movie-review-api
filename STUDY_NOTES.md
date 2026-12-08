# 📘 Конспект: Movie Review API — что было сделано и как повторить самому

> Шпаргалка к индивидуальному проекту week 12 (HackYourFuture Belgium).
> Читается сверху вниз: сначала картина целиком, потом пошаговый рецепт,
> потом грабли, потом опросник для самопроверки (ответы в самом конце).

---

## 1. Проект в одном абзаце

REST API на Spring Boot 3.4 + PostgreSQL: пользователи добавляют фильмы и пишут
на них отзывы с рейтингом 1–5. Связь **один-ко-многим** (Movie → Reviews),
энтити никогда не покидают сервисный слой — наружу отдаются **DTO**, которые
генерируются **MapStruct**-мапперами из **Lombok**-классов. Валидация входа через
`@Valid`, все ошибки — в едином формате через `@RestControllerAdvice`, списки —
через `Page<T>`, частичные обновления — через `PATCH`.

## 2. Архитектура: путь одного запроса

```
HTTP-запрос
   │
   ▼
Controller        принимает JSON в DTO, проверяет @Valid, возвращает статус-коды
   │              (знаний о базе НЕТ — только HTTP)
   ▼
Service           бизнес-логика + транзакции (@Transactional)
   │              здесь живёт Entity ↔ DTO конверсия через Mapper
   ▼
Repository        интерфейс Spring Data JPA (методы пишет за нас Hibernate)
   │
   ▼
PostgreSQL        таблицы movies и reviews (FK movie_id)
```

Правило слоёв: каждый слой знает только о соседнем. Контроллер не трогает
репозиторий напрямую, репозиторий ничего не знает про DTO.

**Entity vs DTO:**
```
Movie (entity)              MovieResponseDTO
├── id                      ├── id
├── title                   ├── title
├── genre                   ├── genre
├── releaseYear             ├── releaseYear
└── reviews → List<Review>  └── reviews → List<ReviewResponseDTO>
                                 (у ReviewResponseDTO НЕТ поля movie —
                                  поэтому в JSON нет цикла)
```

## 3. Пошаговый рецепт «делал бы сам с нуля»

### Шаг 0. Заготовка
start.spring.io → Boot 3.4.x, Java 21, Jar, зависимости: **Web, Spring Data JPA,
Validation, PostgreSQL Driver, DevTools**. Lombok и MapStruct на Initializr есть,
но версии/процессоры всё равно правим руками (шаг 1).

### Шаг 1. pom.xml — самый коварный шаг ⚠️
Три вещи, без которых MapStruct не заработает:
1. `<dependency>` на `mapstruct` (аннотации) — версии нет в Boot BOM, пишем свою.
2. В `maven-compiler-plugin` → `annotationProcessorPaths` **по порядку**:
   `lombok` → `lombok-mapstruct-binding:0.2.0` → `mapstruct-processor`.
3. `<properties>`: `lombok.version` и `mapstruct.version` **явно** —
   BOM внутри `annotationProcessorPaths` НЕ действует.

Симптом ошибки: приложение стартует, но `required a bean of type 'MovieMapper'
that could not be found` — значит `*Impl` не сгенерировался. Проверка:
`mvn clean compile` и посмотреть в `target/generated-sources/annotations/`.

### Шаг 2. application.properties
URL/логин/пароль PostgreSQL, `ddl-auto=update` (таблицы создаются из энтити),
`show-sql=true` на время учёбы — видно, какой SQL генерирует Hibernate.
До этого шага базу и роль надо создать в самом PostgreSQL (один раз, руками).

### Шаг 3. Entity
- `Movie`: `@OneToMany(mappedBy = "movie", cascade = CascadeType.ALL,
  orphanRemoval = true)` — `mappedBy` = имя поля в дочерней энтити,
  NOT имя таблицы. Список инициализируем `new ArrayList<>()`.
- `Review`: `@ManyToOne(fetch = FetchType.LAZY)` + `@JoinColumn(name = "movie_id")`.
- Хелперы `addReview()`/`removeReview()` — ставят **обе стороны** связи.
  Без этого Hibernate не проставит FK или удалит не то.
- `@JsonManagedReference`/`@JsonBackReference` — страховка от бесконечного цикла,
  если энтити всё-таки попадёт в JSON (но главное средство — DTO, шаг 5).
- Lombok: `@Getter @Setter @NoArgsConstructor @AllArgsConstructor`.

### Шаг 4. Repository
`extends JpaRepository<Movie, Long>` — и уже есть save/findById/findAll/delete +
`findAll(Pageable)` → `Page<T>`. Свой запрос — `@Query` с JPQL:
```java
SELECT m FROM Movie m LEFT JOIN m.reviews r
GROUP BY m.id ORDER BY AVG(r.rating) DESC NULLS LAST
```
JPQL — про энтити и их поля (m.reviews), не про таблицы и колонки.
`Pageable` параметром ограничивает выдачу (top-5 = `PageRequest.of(0, 5)`).

### Шаг 5. DTO
- Request (что клиент присылает), Patch (всё nullable), Response (что отдаём).
- Валидация живёт на Request/Patch DTO: `@NotBlank`, `@NotNull`, `@Min`, `@Max`.
- Lombok `@Data`.
- Response-DTO ребёнка не содержит ссылку на родителя → нет цикла в JSON.

### Шаг 6. MapStruct-мапперы
- `@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)` —
  сгенерированный `*Impl` станет Spring-бином. `@Component` на интерфейс НЕ вешаем.
- Вложенная коллекция: `uses = ReviewMapper.class` — MovieMapper сам найдёт,
  чем конвертировать `List<Review>` → `List<ReviewResponseDTO>`.
- `@Mapping(target = "id", ignore = true)` — id назначает база, не клиент.
- PATCH-магия: `@MappingTarget Movie movie` +
  `@BeanMapping(nullValuePropertyMappingStrategy = IGNORE)` —
  null-поля DTO не затирают существующие значения.

### Шаг 7. Exceptions
- Свои `MovieNotFoundException`/`ReviewNotFoundException` extends RuntimeException,
  кидаются из `orElseThrow(...)`.
- `@RestControllerAdvice` перехватывает: not-found → 404,
  `MethodArgumentNotValidException` (это то, что бросает `@Valid`) → 400 со
  списком полей, всё остальное → 500. Тело ошибки — один record `ErrorResponse`.

### Шаг 8. Service
- `@Transactional(readOnly = true)` на всех read-методах — иначе MapStruct
  тронет LAZY-коллекцию вне транзакции → `LazyInitializationException`.
- Создание отзыва: найти фильм → `movie.addReview(review)` → save.
- Удаление отзыва: найти в коллекции фильма → `movie.removeReview(review)` —
  дальше `orphanRemoval = true` сам удалит строку из БД на flush.

### Шаг 9. Controller
- POST создающий ресурс → `201 Created` + заголовок `Location`.
- DELETE → `204 No Content` (пустое тело).
- GET списка → `Page<Dto>`, параметры `page`/`size` с defaultValue.
- `@Valid @RequestBody` — без `@Valid` аннотации валидации просто игнорируются!

### Шаг 10. Запуск и проверка
`mvn spring-boot:run` → Swagger UI на `/swagger-ui/index.html` → прогнать
curl-сценарии из README: сначала happy path, потом ошибки (404, 400),
потом удаления и проверить БД через psql.

## 4. Грабли недели (что ломается чаще всего)

| # | Грабля | Симптом | Лечение |
|---|---|---|---|
| 1 | Порядок процессоров в pom | `bean of type Mapper not found` | lombok → binding → processor |
| 2 | Версии не в `<properties>` | то же самое | BOM не работает внутри processorPaths |
| 3 | `@Component` на интерфейсе маппера | ошибка старта / дубль бина | только `componentModel = SPRING` |
| 4 | Маппинг LAZY вне транзакции | `LazyInitializationException` | `@Transactional(readOnly = true)` |
| 5 | Забыл `mappedBy` / перепутал сторону | `mappedBy reference an unknown target property` | `mappedBy` = поле в Review |
| 6 | Одна сторона связи | FK = null, отзыв «теряется» | хелперы add/removeReview |
| 7 | Энтити наружу | цикл Movie→Review→Movie→… в JSON | DTO без ссылки на родителя |
| 8 | PATCH без ignore-null | поля затираются null-ами | `NullValuePropertyMappingStrategy.IGNORE` |
| 9 | `@Valid` забыт | невалидные данные уходят в БД | `@Valid` на каждом `@RequestBody` |
| 10 | `subList()` вместо Page | препод грустит | `Pageable` + `Page<T>` |

## 5. Честный список «что можно улучшить дальше»

- **Тесты** — сейчас их нет: `@SpringBootTest` + `MockMvc` на контроллеры,
  unit-тесты мапперов. Первый кандидат на добавление.
- **N+1 запросов** — список фильмов грузит отзывы отдельным запросом на каждый
  фильм. Лечится `@EntityGraph(attributePaths = "reviews")`, но с пагинацией
  Hibernate тогда пагинирует в памяти — осознанный trade-off, обсуждается с ментором.
- **PUT** — полная замена ресурса (в задании был только PATCH).
- **Flyway/Liquibase** — вместо `ddl-auto=update` в продакшене.
- **Security** — аутентификация (сейчас API открыт всем).
- **Сортировка/фильтры** — `GET /movies?genre=Sci-Fi&sort=title,asc`.
- **Frontend** — страница на HTML/JS поверх API (привет, JavaScript-курс).

---

## 6. 🎯 Опросник для самопроверки

> Отвечай вслух/письменно, не подглядывая. Ответы — в разделе 7.

1. Почему нельзя возвращать entity напрямую из контроллера? Назови 3 причины.
2. Что означает `mappedBy = "movie"` и на какой стороне связи он пишется?
3. В чём разница между `cascade = CascadeType.ALL` и `orphanRemoval = true`?
4. Почему `@ManyToOne` делают `FetchType.LAZY` и чем это оборачивается при маппинге в DTO?
5. Что такое `LazyInitializationException` и как мы её победили в сервисах?
6. Почему в `ReviewResponseDTO` нет поля `movie`? Какую проблему это решает?
7. Что делает `componentModel = SPRING` в `@Mapper`? Почему нельзя добавить `@Component` на сам интерфейс?
8. Почему Lombok в `annotationProcessorPaths` обязан стоять ПЕРЕД `mapstruct-processor`?
9. Зачем нужен `lombok-mapstruct-binding`?
10. Как PATCH-маппер понимает, что null в DTO означает «не трогать поле», а не «записать null»?
11. Чем PATCH отличается от PUT?
12. Какой статус-код и какой заголовок должен вернуть POST, создавший ресурс?
13. Что произойдёт, если забыть `@Valid` перед `@RequestBody`?
14. Какое исключение Spring бросает при провале валидации и кто его превращает в красивый 400?
15. Зачем нужен `@RestControllerAdvice`, если на исключениях уже висит `@ResponseStatus`?
16. Чем `Page<T>` отличается от `List<T>` в ответе? Какие query-параметры его управляют?
17. Разбери запрос top-rated: зачем там `LEFT JOIN`, `GROUP BY`, `AVG` и `NULLS LAST`?
18. Почему недостаточно просто `movie.getReviews().add(review)`? Что делает хелпер `addReview()`?
19. Что делает `spring.jpa.hibernate.ddl-auto=update` и почему в продакшене так не делают?
20. Что произойдёт при `DELETE /movies/1`, если у фильма три отзыва? Какой механизм за это отвечает?
21. Почему бизнес-логика живёт в сервисе, а не в контроллере?
22. Зачем `DataSeeder` проверяет `count() > 0` перед наполнением базы?

---

## 7. Ответы

1. **Безопасность** (утекут внутренние поля), **циклы в JSON** (bidirectional-связи
   сериализуются бесконечно), **нет контроля контракта** (клиент увидит схему БД
   и сможет прислать лишнее). Плюс ленивая загрузка может упасть прямо во время
   сериализации.
2. «Связь уже описана полем `movie` в энтити Review; не дублируй её колонкой».
   Пишется на **не владеющей** стороне — у родителя (`Movie`), владеет FK — ребёнок.
3. `CascadeType.ALL` — операции над родителем (persist/merge/remove…) каскадируют
   на детей. `orphanRemoval` — если ребёнка **убрали из коллекции** (он стал
   «сиротой»), Hibernate удалит его из БД при flush. Первое про операции,
   второе про отвязывание.
4. Чтобы не тянуть тяжёлые коллекции/родителей, пока они не нужны (меньше SQL,
   меньше памяти). Оборотная сторона: обращение к LAZY-полю вне открытой
   транзакции → `LazyInitializationException`.
5. Обращение к ленивой коллекции после закрытия сессии Hibernate. Побеждаем
   `@Transactional(readOnly = true)` на read-методах сервиса — маппинг в DTO
   происходит внутри транзакции, пока сессия жива. (Альтернативы: fetch join,
   `@EntityGraph`, OSIV — у нас выбран самый явный вариант.)
6. Циклическую ссылку Movie→Review→Movie в JSON. DTO — плоский снимок данных:
   у отзыва достаточно id/rating/comment/author, родитель не нужен.
7. Говорит MapStruct сгенерировать `*Impl` с аннотацией `@Component` — маппер
   становится Spring-бином для инъекции. Свой `@Component` на интерфейсе приведёт
   к попытке зарегистрировать сам интерфейс (или дубль бина) — ошибка контекста.
8. Оба — annotation processors, работают на компиляции. MapStruct генерирует код,
   **вызывающий геттеры/сеттеры**, которые создаёт Lombok. Если MapStruct отработает
   первым, он увидит класс без методов и не сможет ничего смаппить.
9. Мостик между двумя процессорами: даёт MapStruct корректно видеть
   Lombok-сгенерированные методы в рамках одного раунда компиляции
   (без него маппер иногда компилируется пустым).
10. `@BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)`
    на update-методе с `@MappingTarget`: null-значения источника пропускаются,
    в энтити остаются прежние значения.
11. PUT — **полная замена** ресурса (что не прислал — обнулится/сбросится),
    PATCH — **частичное обновление** (применяются только присланные поля).
    Поэтому у нас отдельный `MoviePatchDTO`, где все поля nullable.
12. `201 Created` + заголовок `Location: /movies/{id}` (у нас —
    `ResponseEntity.created(uri).body(dto)`).
13. Валидация не выполнится: аннотации `@NotBlank`/`@Min` на DTO просто
    проигнорируются, и мусор уедет в базу (или упадёт позже на NOT NULL-колонке
    некрасивым 500).
14. `MethodArgumentNotValidException`. Ловит `GlobalExceptionHandler`
    (`@RestControllerAdvice`) и превращает в 400 с перечислением
    «поле: сообщение» по всем `FieldError`.
15. `@ResponseStatus` даёт только статус и дефолтное тело ошибки. Advice позволяет
    вернуть **единый формат** `{status, message, timestamp}` для ВСЕХ ошибок
    (404, 400, 500) в одном месте — кросс-режущая озабоченность, DRY.
16. `Page<T>` = данные + метаданные: `totalElements`, `totalPages`, `number`,
    `first/last` — клиент знает, сколько всего и где он. Управляется параметрами
    `page` (с 0) и `size`. `List<T>` — просто данные без контекста.
17. `LEFT JOIN m.reviews r` — чтобы фильмы **без** отзывов тоже попали в выборку
    (у них AVG = NULL). `GROUP BY` — схлопываем строки join'а обратно в один фильм.
    `AVG(r.rating)` — средний рейтинг для сортировки. `NULLS LAST` — в Postgres
    NULL по умолчанию считается больше всех и всплыл бы ПЕРВЫМ при DESC;
    явно отправляем фильмы без отзывов в конец.
18. `add()` обновит только коллекцию в памяти, но у `review.movie` останется
    null → FK не проставится (или упадёт NOT NULL). Хелпер делает оба действия:
    `reviews.add(review)` И `review.setMovie(this)` — связь консистентна с двух сторон.
19. При старте Hibernate сравнивает энтити со схемой БД и сам создаёт/добавляет
    таблицы и колонки. В продакшене нельзя: изменения непредсказуемы и
    неконтролируемы (может молча добавить колонку или потерять данные),
    миграции должны быть версионируемыми — Flyway/Liquibase.
20. Удалятся фильм И все три отзыва одним `DELETE /movies/1`. Отвечает
    `cascade = CascadeType.ALL` на `@OneToMany` (remove каскадирует на детей).
21. Контроллер — про HTTP (статусы, (де)сериализация, валидация входа). Сервис —
    про бизнес-правила и **границы транзакций**. Если смешать, логику нельзя ни
    переиспользовать (другой контроллер/планировщик), ни протестировать отдельно.
22. Иначе каждый рестарт приложения вставлял бы те же 8 фильмов заново —
    дубликаты. `count() > 0` делает наполнение идемпотентным: сид только на пустую базу.
