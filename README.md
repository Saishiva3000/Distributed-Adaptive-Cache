# Distributed Adaptive Cache

An in-memory key-value cache for Java applications, built to run across several nodes and adjust itself to the traffic it receives.

Most caches treat every key the same. Real traffic is uneven: a few hot keys often get most of the requests and overload the node that holds them. This project aims to detect those keys while the cache is running and spread their load, without anyone changing the configuration.

> **Status: in development.** A single cache node works today. The gateway, multi-node routing and adaptive features are being built, and there is no published dependency yet. See [Status](#status).

## Architecture

This is the design the project is building towards.

```mermaid
flowchart TD
    App[Your application] --> Client[Client library]
    Client --> Gateway[Gateway: picks the node that owns the key]
    Gateway --> A[Cache node A]
    Gateway --> B[Cache node B]
    Gateway --> C[Cache node C]
    A & B & C -. access statistics .-> Controller[Adaptive controller]
    Controller -. replicate hot keys, tune eviction .-> A & B & C
```

| Part | Job |
|---|---|
| **Client library** | Gives your application simple `get`, `set`, `del` and `expire` calls |
| **Gateway** | Receives requests and uses consistent hashing to find the node that owns each key |
| **Cache node** | Stores keys in memory, expires them, and evicts entries when memory is full |
| **Adaptive controller** | Watches how keys are used, copies hot keys to more nodes, and tunes eviction |

Consistent hashing means that adding or removing a node moves only a small share of the keys, instead of nearly all of them.

### Inside a cache node

- **Event loop:** one thread serves all connections using non-blocking I/O, so commands run one at a time and need no locks.
- **Hash map:** resizes in small steps, so growing the map does not cause one long pause.
- **Expiry:** keys with a time limit are kept in a heap ordered by expiry time.
- **Eviction:** when memory is full, the node samples a few random keys and removes the worst one, by LRU (least recently used) or LFU (least frequently used).
- **Idle connections:** closed after 3 minutes without activity.

## Quick start

You need Git and JDK 25. Gradle is downloaded automatically the first time you run it.

```bash
git clone https://github.com/Saishiva3000/Distributed-Adaptive-Cache.git
cd Distributed-Adaptive-Cache
```

Start a cache node, which listens on `localhost:4050`:

```bash
./gradlew :server:run
```

In a second terminal, start the command-line client:

```bash
./gradlew :client:run -q --console=plain
```

On Windows, use `.\gradlew.bat` instead of `./gradlew`.

Then type commands. This is a full session, with each reply below its command:

```text
set user:1 Shiva
1
get user:1
Shiva
expire user:1 60
Shiva
del user:1
1
get user:1
(nil)
```

## Commands

| Command | What it does | Reply |
|---|---|---|
| `set key value` | Stores a value, replacing any existing one | `1` |
| `get key` | Reads a value | The value, or nil if the key does not exist |
| `del key` | Deletes a key | `1` if it was deleted, `0` if it did not exist |
| `expire key seconds` | Deletes the key after that many seconds | The value, or nil if the key does not exist |

- Keys and values are UTF-8 strings.
- One request can be at most 8,196 bytes.
- Replacing a value with `set` keeps the key's existing expiry time.
- The command-line client splits its input on spaces, so values typed there cannot contain spaces. The protocol itself has no such limit.

## Using it in your application

### Planned: a Java dependency

The goal is to let you add the client library to your build and call the cache directly. **This does not exist yet.** The API will look roughly like this:

```java
try (CacheClient cache = CacheClient.connect("localhost", 4050)) {
    cache.set("user:1", "Shiva");
    cache.expire("user:1", Duration.ofMinutes(5));
    String name = cache.get("user:1");
}
```

### Today: the TCP protocol

Until then, any language can talk to a node over TCP. All integers are 4 bytes, big-endian, and every message starts with the length of its body.

```text
Request:  [body length] [argument count] ([argument length] [argument bytes])...
Reply:    [body length] [type: 1 byte] [data]
```

| Type | Meaning | Data |
|---|---|---|
| `1` | String | `[length] [UTF-8 bytes]` |
| `2` | Integer | `[4-byte integer]` |
| `3` | Boolean | `[1 byte]` |
| `4` | Array | `[item count]`, then each item with its own type |
| `5` | Error | `[length] [UTF-8 message]` |
| `6` | Nil | none |

For example, `get a` is sent as:

```text
00 00 00 10   body length: 16
00 00 00 02   2 arguments
00 00 00 03   67 65 74      "get"
00 00 00 01   61            "a"
```

You can send several requests without waiting. Replies come back in the same order.

## Configuration

These settings are currently constants in the code. Making them configurable at startup is planned.

| Setting | Default | Where |
|---|---|---|
| Address | `localhost:4050` | `server.java` |
| Memory limit | 64 MB (estimated entry size) | `maxMemory` in `server.java` |
| Eviction policy | LRU | `policy` in `server.java` |
| Idle connection timeout | 3 minutes | `idleTimeout` in `Connection.java` |

A node has no authentication or encryption, and its data is lost when it stops.

## Project structure

```text
├── protocol/   Message format shared by every module
├── server/     Cache node
│   ├── core/       networking and commands
│   └── engine/     storage, expiry and eviction
├── client/     Command-line client
└── gateway/    Request routing (in progress)
```

Java sources are in each module's `src/main/java` folder. To build the modules that are ready:

```bash
./gradlew :protocol:build :server:build :client:build
```

The gateway does not compile yet, so a plain `./gradlew build` fails.

## Status

**Working**
- [x] `get`, `set`, `del` and `expire`
- [x] Key expiry
- [x] Memory limit with LRU and LFU eviction
- [x] Idle connection timeouts

**Distributed cache**
- [ ] Gateway *(in progress)*
- [ ] Startup configuration, including the port
- [ ] Consistent hashing
- [ ] Replication and failure handling

**Java dependency**
- [ ] Client library with a public API
- [ ] Published package
- [ ] Automated tests

**Adaptive behaviour**
- [ ] Hot-key detection
- [ ] Extra copies of hot keys
- [ ] Eviction that adjusts to the workload
- [ ] Benchmarks with uniform and skewed traffic
