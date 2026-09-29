# JIT Observatory (MVP)

Мінімальна аплікація для читання та live-стрімінгу **JFR JIT-подій**.

## Можливості (v0.1)

1. **Читання `.jfr` файлу** — показує Compilation / Inlining / Deoptimization події
2. **Live stream** — стрімить JIT-події з поточної JVM у реальному часі
3. **Фільтр за пакетом** — `--package com.bookcalendar`

## Вимоги

- JDK 21+ (JFR streaming API)

## Збірка

```bash
cd jit-observatory
mvn -q package
```

## Використання

### 1. Читати готовий .jfr файл

```bash
java -jar target/jit-observatory-0.1.0-SNAPSHOT.jar file recording.jfr
java -jar target/jit-observatory-0.1.0-SNAPSHOT.jar file recording.jfr --package com.observe
```

### 2. Live stream у поточній JVM

```bash
java -jar target/jit-observatory-0.1.0-SNAPSHOT.jar live
java -jar target/jit-observatory-0.1.0-SNAPSHOT.jar live --package com.observe
```

### 3. Спостерігати за іншою JVM (JitLab)

**Крок A — запустити додаток з JFR:**

```bash
java -XX:StartFlightRecording=name=jit,settings=profile,disk=true,maxage=15m,filename=jitlab.jfr \
     -cp target/classes com.observe.JitLab
```

**Крок B — після завершення (або зняти запис через jcmd) прочитати файл:**

```bash
java -jar jit-observatory.jar file jitlab.jfr --package com.observe
```

**Або continuous recording + dump:**

```bash
# у процесі JitLab
jcmd <pid> JFR.start name=jit settings=profile
# ... працює ...
jcmd <pid> JFR.dump name=jit filename=jitlab.jfr
jcmd <pid> JFR.stop name=jit
```

## Що показується

| Подія     | Опис                                        |
|-----------|---------------------------------------------|
| `COMPILE` | Метод скомпільовано (level, OSR, size, час) |
| `INLINE`  | Рішення про інлайнінг (OK / FAIL + причина) |
| `DEOPT`   | Деоптимізація                               |
| `FAIL`    | Невдала компіляція                          |

## Наступні кроки

- Підключення до **іншої** JVM через `EventStream.openRepository()`
- Агрегація по методах (hot methods table)
- Простий UI (JavaFX)
- Method detail panel
