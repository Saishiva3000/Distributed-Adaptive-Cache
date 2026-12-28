# Distributed Adaptive Cache

A distributed in-memory caching system that dynamically adapts its caching behavior based on workload characteristics.

Instead of treating every key equally, the system continuously observes access patterns and uses that information to make caching decisions such as identifying hot keys, managing memory pressure, and adapting key placement.

> **Status:** 🚧 Work in Progress

---

## Why this project?

Traditional caches generally treat caching as a simple operation:

```text
GET key
   ↓
Cache
   ↓
Return value
```

But real workloads are rarely uniform.

A small number of keys may receive a huge percentage of requests:

```text
100 million requests

Key A → 35 million
Key B → 20 million
Key C → 10 million
Key D → 5 million
Others → 30 million
```

This creates problems such as:

* Hot keys
* Uneven node load
* Memory pressure
* Cache churn
* Replication overhead
* Network hotspots
* Inefficient eviction decisions

This project explores whether a distributed cache can **observe its workload and adapt to it automatically**.

---

# Core Idea

The cache is built around a feedback loop:

```text
                 ┌──────────────────┐
                 │     Requests     │
                 └────────┬─────────┘
                          │
                          ▼
                 ┌──────────────────┐
                 │   Cache Nodes    │
                 └────────┬─────────┘
                          │
                          ▼
                 ┌──────────────────┐
                 │ Access Tracking  │
                 └────────┬─────────┘
                          │
                          ▼
                 ┌──────────────────┐
                 │ Workload Analysis│
                 └────────┬─────────┘
                          │
                          ▼
                 ┌──────────────────┐
                 │ Adaptive Policy  │
                 └────────┬─────────┘
                          │
                          ▼
                 ┌──────────────────┐
                 │ Cache Adjustment │
                 └──────────────────┘
                          │
                          └───────────────┐
                                          │
                                          ▼
                                  Observe again
```

The system therefore follows:

```text
Observe → Analyze → Adapt → Observe
```

rather than relying entirely on static cache configuration.

---

# Architecture

```text
                         ┌──────────────┐
                         │    Client    │
                         └──────┬───────┘
                                │
                                ▼
                    ┌─────────────────────┐
                    │   Cache Gateway     │
                    └──────────┬──────────┘
                               │
                     ┌─────────▼─────────┐
                     │ Routing / Hashing │
                     └─────────┬─────────┘
                               │
              ┌────────────────┼────────────────┐
              │                │                │
              ▼                ▼                ▼
       ┌────────────┐   ┌────────────┐   ┌────────────┐
       │ Cache core.Node │   │ Cache core.Node │   │ Cache core.Node │
       │     A      │   │     B      │   │     C      │
       └─────┬──────┘   └─────┬──────┘   └─────┬──────┘
             │                │                │
             └────────────────┼────────────────┘
                              │
                              ▼
                    ┌────────────────────┐
                    │ Access Statistics  │
                    └─────────┬──────────┘
                              │
                              ▼
                    ┌────────────────────┐
                    │ Adaptive Controller│
                    └─────────┬──────────┘
                              │
                              ▼
                    ┌────────────────────┐
                    │ Policy / Decisions │
                    └────────────────────┘
```

---

# Key Concepts

## 1. Distributed Key Placement

Keys must be distributed across multiple cache nodes.

A simplified approach:

```text
hash(key) → node
```

For example:

```text
user:1001 → core.Node A
user:1002 → core.Node C
user:1003 → core.Node B
user:1004 → core.Node A
```

The system must also handle changes in the cluster without unnecessarily moving large amounts of data.

Possible approaches include:

* Consistent hashing
* Virtual nodes
* Partition ownership
* Replication

---

# 2. Hot Key Detection

One of the central ideas of the project is identifying keys whose access frequency is significantly higher than the rest of the workload.

Example:

```text
Key             Requests
─────────────────────────
product:1       12,000,000
product:2        8,500,000
product:3        7,900,000
product:4           120
product:5            83
```

A static cache may treat all five keys similarly.

An adaptive cache can recognize:

```text
product:1 → HOT
product:2 → HOT
product:3 → HOT
product:4 → NORMAL
product:5 → NORMAL
```

This information can then influence caching decisions.

---

# 3. Adaptive Hot-Key Handling

A hot key can become a bottleneck if every request is routed to the same cache node.

```text
             1,000,000 requests
                    │
                    ▼
              ┌──────────┐
              │  key-X   │
              └────┬─────┘
                   │
                   ▼
              ┌──────────┐
              │ core.Node A   │
              └──────────┘
```

The node containing the key becomes disproportionately loaded.

An adaptive strategy can detect the hotspot and change how the key is served.

Conceptually:

```text
Normal key

Client
  │
  ▼
core.Node A
  │
  ▼
key-X
```

becomes:

```text
Hot key

              ┌─► core.Node A
              │
Client ───────┼─► core.Node B
              │
              └─► core.Node C
```

This creates additional copies/serving locations only when the workload justifies them.

---

# 4. Adaptive Replication

Replication does not have to be identical for every key.

For example:

```text
Cold key
replicas = 1

Normal key
replicas = 2

Hot key
replicas = 3
```

The system can make replication decisions based on observed access frequency and load.

This creates a trade-off:

```text
More replicas
      │
      ├── Lower request concentration
      ├── Better read distribution
      │
      └── Higher memory + replication cost
```

The goal is therefore not simply:

> Replicate everything.

Instead:

> Replicate selectively when the workload makes it worthwhile.

---

# 5. Memory Management

Every cache node has finite memory.

When memory becomes constrained, the system needs to decide which entries should remain cached.

Possible eviction signals include:

* Recency
* Frequency
* TTL
* Entry size
* Access rate
* Hotness
* Memory cost

The project can experiment with policies such as:

```text
LRU
LFU
TTL
Hybrid policies
Adaptive policies
```

A potential adaptive policy can consider both:

```text
How often is this key accessed?
              +
How recently was it accessed?
              +
How expensive is it to retain?
```

---

# 6. Cache Admission

Caching something is not always beneficial.

Consider:

```text
GET A → once
GET B → 1,000,000 times
```

Caching both keys consumes memory, but B provides substantially more cache value.

Therefore, the system can distinguish between:

```text
Request
   │
   ▼
Should this value enter the cache?
   │
   ├── No → don't cache
   │
   └── Yes
        │
        ▼
      Cache
```

This makes cache admission another adaptive decision.

---

# 7. TTL and Expiration

Entries can have expiration times:

```text
Key: user:123
TTL: 300 seconds
```

The cache must ensure expired entries are not incorrectly served.

Expiration can be handled through mechanisms such as:

* Lazy expiration
* Active expiration
* TTL metadata
* Background cleanup

The project explores the trade-offs between CPU usage, memory usage, and expiration accuracy.

---

# 8. Concurrency

Multiple clients can access and modify the same key simultaneously.

Example:

```text
Client A ──┐
           │
Client B ──┼──► key-X
           │
Client C ──┘
```

The cache therefore needs to reason about:

* Concurrent reads
* Concurrent writes
* Atomic operations
* Race conditions
* Expiration races
* Replication races

---

# 9. Distributed Consistency

Once multiple nodes contain copies of a key, updates become a distributed coordination problem.

Example:

```text
          key-X = 100

        ┌───────────────┐
        │               │
        ▼               ▼
     core.Node A           core.Node B
     value=100        value=100
```

An update occurs:

```text
SET key-X 200
```

Now the system must determine how the new value reaches replicas.

```text
core.Node A
  │
  │ update
  ▼
core.Node B
```

This raises questions around:

* Replication order
* Stale reads
* Failure during replication
* Retry behavior
* Versioning
* Eventual consistency

---

# 10. Failure Handling

Distributed caches must assume nodes can disappear.

Example:

```text
        core.Node A
          X
       crashed
```

The cluster needs to determine:

```text
Where should requests go now?
```

If replicas exist:

```text
core.Node A
  X

core.Node B ──► replica
core.Node C ──► replica
```

the system can continue serving the key from another node.

---

# Request Flow

A normal request:

```text
Client
  │
  │ GET key
  ▼
Gateway
  │
  │ locate key
  ▼
Cache core.Node
  │
  ├── HIT ──────► return value
  │
  └── MISS
        │
        ▼
   Load from source
        │
        ▼
   Cache admission
        │
        ▼
   Return value
```

---

# Adaptive Request Flow

The interesting case occurs when the workload changes.

```text
                  Request
                     │
                     ▼
               Cache core.Node
                     │
                     ▼
              Access Tracker
                     │
                     ▼
              Hotness Analysis
                     │
             ┌───────┴────────┐
             │                │
        Normal key         Hot key
             │                │
             ▼                ▼
       Normal policy    Adaptive policy
                              │
                              ▼
                     Replicate / relocate /
                     change admission /
                     alter eviction behavior
```

The cache therefore changes its behavior based on observed workload rather than relying exclusively on static configuration.

---

# Design Goals

The project focuses on exploring:

* Distributed key-value storage
* High-throughput in-memory operations
* Hot-key detection
* Adaptive caching
* Selective replication
* Cache admission
* Eviction strategies
* Consistent hashing
* TTL and expiration
* Distributed coordination
* Failure recovery
* Memory management
* Concurrency

---

# Engineering Questions

The project is driven by questions such as:

### Hot Keys

* How can hot keys be detected efficiently?
* How frequently should hotness be recalculated?
* Can hot-key detection itself become expensive?
* How should a key stop being considered hot?

### Replication

* When is replicating a key worth the memory cost?
* How many replicas should a hot key receive?
* How are replicas removed when demand decreases?
* What happens when a replica becomes stale?

### Eviction

* Is LRU sufficient for every workload?
* When does LFU perform better?
* Can eviction decisions incorporate key size?
* Can the cache dynamically change eviction behavior?

### Distribution

* How should keys be distributed?
* What happens when nodes join or leave?
* How much data needs to move?
* How should replicas be placed?

### Failures

* What happens when a cache node crashes?
* How quickly can ownership be recovered?
* What happens to keys that existed only on the failed node?
* How should replication failures be handled?

### Performance

* What is the latency of GET/SET?
* How does throughput change with increasing nodes?
* What happens under a highly skewed workload?
* How much overhead does adaptive behavior introduce?

---

# Example Workload

The cache can be evaluated against different workload distributions.

### Uniform workload

```text
Key A ── 20%
Key B ── 20%
Key C ── 20%
Key D ── 20%
Key E ── 20%
```

### Skewed workload

```text
Key A ── 50%
Key B ── 20%
Key C ── 10%
Others ─ 20%
```

### Hot-key workload

```text
Key A ── 90%
Others ─ 10%
```

The adaptive behavior can then be compared across these workloads.

---

# Technology Stack

### Core

* Java
* Concurrent data structures
* TCP / networking
* Custom cache protocol

### Distributed Systems

* Consistent hashing
* Replication
* core.Node discovery
* Failure detection
* Distributed coordination

### Storage / Infrastructure

* In-memory storage
* Persistence *(planned)*
* Docker
* Docker Compose

### Observability

* Metrics
* Prometheus *(planned)*
* Grafana *(planned)*

---

# Project Structure

```text
Distributed-Adaptive-Cache/
│
├── server/
│   ├── src/
│   └── ...
│
├── client/
│   ├── src/
│   └── ...
│
├── gateway/
│   ├── src/
│   └── ...
│
├── cluster/
│   ├── src/
│   └── ...
│
├── protocol/
│   ├── src/
│   └── ...
│
├── benchmark/
│   ├── src/
│   └── ...
│
├── docker-compose.yml
└── README.md
```

---

# Example

Basic operations:

```text
SET user:123 "Shiva"
```

```text
GET user:123
```

```text
DEL user:123
```

The distributed layer determines which cache node owns the key.

```text
hash("user:123")
        │
        ▼
   Partition
        │
        ▼
     core.Node B
```

As access patterns change, the adaptive layer can modify how the key is served.

---

# Performance Evaluation

A major part of the project is measuring behavior rather than assuming that an adaptive strategy is beneficial.

Important measurements include:

```text
Throughput
Latency
P50 / P95 / P99
Cache hit ratio
Memory utilization
Network traffic
Replication overhead
Hot-key concentration
core.Node load distribution
Eviction rate
```

Example benchmark:

```text
                 ┌────────────────────┐
                 │ Workload Generator  │
                 └─────────┬──────────┘
                           │
                           ▼
                 ┌────────────────────┐
                 │ Distributed Cache  │
                 └─────────┬──────────┘
                           │
                           ▼
                 ┌────────────────────┐
                 │ Metrics Collection │
                 └─────────┬──────────┘
                           │
                           ▼
                 ┌────────────────────┐
                 │ Benchmark Analysis │
                 └────────────────────┘
```

---

# Roadmap

* [x] Basic key-value operations
* [ ] TTL support
* [ ] LRU/LFU eviction
* [ ] Consistent hashing
* [ ] Multi-node cluster
* [ ] core.Node discovery
* [ ] Replication
* [ ] Failure detection
* [ ] Hot-key detection
* [ ] Adaptive replication
* [ ] Adaptive cache admission
* [ ] Adaptive eviction
* [ ] Workload generator
* [ ] Benchmark suite
* [ ] Persistence
* [ ] Metrics
* [ ] Prometheus integration
* [ ] Grafana dashboards
* [ ] Failure-injection testing
* [ ] Large-scale benchmarking

---

# What I am Learning Through This Project

This project is an exploration of what happens when a cache moves beyond the traditional:

```text
GET → HashMap → Value
```

model.

The goal is to understand how a distributed cache can react to workload changes while dealing with the fundamental constraints of distributed systems:

```text
                Workload
                   │
                   ▼
              Observation
                   │
                   ▼
                Decision
                   │
                   ▼
                Adaptation
                   │
                   ▼
        ┌─────────────────────┐
        │ Distributed System  │
        │                     │
        │ consistency         │
        │ failures            │
        │ memory              │
        │ latency             │
        │ network             │
        └──────────┬──────────┘
                   │
                   ▼
               New workload
                   │
                   └──────► Observe again
```

Rather than implementing a static cache configuration, the project investigates whether caching policies can continuously adapt to the workload while keeping the overhead of adaptation lower than the performance benefit it provides.
