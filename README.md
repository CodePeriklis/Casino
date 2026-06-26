# Casino

### To-do

- [ ] Cleanup xml -> REACT -- 1/2 days --
- [ ] Backup Workers ( στο config να βάζεις πόσα backups θέλεις να υπάρχουν ) -- 2/3 days --
- [x] Backup Master -- 1 day --
- [ ] Log Out -- 30min --
- [x] Add Game to Favorites -- 0.5 day --
- [ ] LeaderBoard -- 0.5 day --
- [ ] Manager DashBoard -- 3 days --
- [ ] Transaction System (deposit, withdraw...) -- 3 days --
- [ ] Clean up directory (it is too long)

### How to run from project (from terminal ):

1. Start Docker Desktop
2. Go to the correct directory:
   cd "...froutaBackendFInal\froutaBackEndFinal\froutaBackEnd\frouta\froutakia\froutakia"
3. Compile:
   javac -encoding UTF-8 -cp "json-20240303.jar" -d "target\classes" "@target\sources.txt"
4. Run RandomGenerator: java -cp "target\classes;json-20240303.jar" frout.RandomGeneratorServer
5. Run Reducer: java -cp "target\classes;json-20240303.jar" frout.Reducer.ReducerServer
6. Run Worker0: java -cp "target\classes;json-20240303.jar" frout.Worker.WorkerServer 0
7. Run Worker1: java -cp "target\classes;json-20240303.jar" frout.Worker.WorkerServer 1
8. Run Worker2: java -cp "target\classes;json-20240303.jar" frout.Worker.WorkerServer 2
9. Run Master0: java -cp "target\classes;json-20240303.jar" frout.Master.MasterServer 0
10. Run Master1: java -cp "target\classes;json-20240303.jar" frout.Master.MasterServer 1
11. Run Master2: java -cp "target\classes;json-20240303.jar" frout.Master.MasterServer 2
12. Run HAProxy 1st command: docker rm -f frout-haproxy
13. Run HAProxy 2st command: docker run --rm --name frout-haproxy -p 4321:4321 -p 8404:8404 -v "${PWD}\config\haproxy-local-docker.cfg:/usr/local/etc/haproxy/haproxy.cfg:ro" haproxy:latest
14. Run Manager: java -cp "target\classes;json-20240303.jar" frout.Manager
15. Run Player: Android Studio

For browser stats: http://localhost:8404/ (It shows how many masters are working and how much data they have taken, their weights etc)

### How to add more masters:

## Step 1

go to config/runtime-local.properties and below the already added masters add one more, for example:
frout.master.3.bindHost=127.0.0.1
frout.master.3.port=5004
frout.master.3.backlog=500

## Step 2

go to config/haproxy-local-docker.cfg and at the end add your master and his weight, for example:
server master3 host.docker.internal:5004 check weight 2

! Be sure to Compile before running the program again !

To run the new Master, run: java -cp "target\classes;json-20240303.jar" frout.Master.MasterServer 3

### Current Program Architecture:

## Distributed System Architecture

```mermaid
flowchart TD
    %% =====================================================
    %% Client Layer
    %% =====================================================
    subgraph ClientLayer["Client Layer"]
        Manager["Manager CLI<br/>Admin actions:<br/>add / update / remove games"]
        Player["Android Player App<br/>Player actions:<br/>search / play / balance / rating"]
    end

    %% =====================================================
    %% Load Balancer Layer
    %% =====================================================
    subgraph LoadBalancerLayer["Load Balancer Layer"]
        HAProxy["HAProxy TCP Load Balancer<br/>Entrypoint: localhost:4321<br/>Algorithm: weighted round-robin"]
        HAStats["HAProxy Stats Page<br/>localhost:8404"]
    end

    Manager -->|"Java socket request"| HAProxy
    Player -->|"Java socket request"| HAProxy
    HAStats -.->|"Shows UP / DOWN status<br/>and traffic counters"| HAProxy

    %% =====================================================
    %% Master Layer
    %% =====================================================
    subgraph MasterLayer["Master Layer"]
        Master0["Master 0<br/>Port: 5001<br/>Weight: 5"]
        Master1["Master 1<br/>Port: 5002<br/>Weight: 3"]
        Master2["Master 2<br/>Port: 5003<br/>Weight: 1"]
    end

    HAProxy -->|"Most requests"| Master0
    HAProxy -->|"Medium traffic"| Master1
    HAProxy -->|"Fewer requests"| Master2

    HAProxy -.->|"TCP health check"| Master0
    HAProxy -.->|"TCP health check"| Master1
    HAProxy -.->|"TCP health check"| Master2

    %% =====================================================
    %% Worker Layer
    %% =====================================================
    subgraph WorkerLayer["Worker Layer"]
        Worker0["Worker 0<br/>Port: 6000<br/>Stores primary data<br/>and replica data"]
        Worker1["Worker 1<br/>Port: 6001<br/>Stores primary data<br/>and replica data"]
        Worker2["Worker 2<br/>Port: 6002<br/>Stores primary data<br/>and replica data"]
    end

    Master0 -->|"Routes requests"| Worker0
    Master0 -->|"Routes requests"| Worker1
    Master0 -->|"Routes requests"| Worker2

    Master1 -->|"Routes requests"| Worker0
    Master1 -->|"Routes requests"| Worker1
    Master1 -->|"Routes requests"| Worker2

    Master2 -->|"Routes requests"| Worker0
    Master2 -->|"Routes requests"| Worker1
    Master2 -->|"Routes requests"| Worker2

    %% =====================================================
    %% Worker Replication Ring
    %% =====================================================
    Worker0 -->|"Successor replication"| Worker1
    Worker1 -->|"Successor replication"| Worker2
    Worker2 -->|"Successor replication"| Worker0

    %% =====================================================
    %% Reducer Layer
    %% =====================================================
    subgraph ReducerLayer["Reducer Layer"]
        Reducer["Reducer Server<br/>Receives partial results<br/>and performs aggregation"]
    end

    Worker0 -->|"Aggregation / reduce request"| Reducer
    Worker1 -->|"Aggregation / reduce request"| Reducer
    Worker2 -->|"Aggregation / reduce request"| Reducer

    %% =====================================================
    %% Random Generator Layer
    %% =====================================================
    subgraph RandomGeneratorLayer["Random Generator Layer"]
        RandomGenerator["Random Generator Server<br/>Generates random game outcomes"]
    end

    Worker0 -->|"Random number request"| RandomGenerator
    Worker1 -->|"Random number request"| RandomGenerator
    Worker2 -->|"Random number request"| RandomGenerator

    %% =====================================================
    %% Failure Handling
    %% =====================================================
    subgraph FailureHandling["Failure Handling"]
        MasterFailover["Master Failover<br/>If a Master fails, HAProxy marks it DOWN<br/>and stops forwarding traffic to it"]
        WorkerFailover["Worker Failover<br/>If a primary Worker fails,<br/>the Master retries through the successor replica"]
        WorkerRecovery["Worker Recovery<br/>When a Worker restarts,<br/>it restores missing data from replicas"]
    end

    HAProxy -.-> MasterFailover
    WorkerLayer -.-> WorkerFailover
    WorkerLayer -.-> WorkerRecovery
```

### Architecture Summary

The system uses a distributed multi-master architecture. The Manager CLI and Android Player do not communicate directly with a specific Master. Instead, both clients send requests to a single stable entrypoint: `localhost:4321`.

HAProxy acts as a TCP load balancer in front of the Master layer. It uses weighted round-robin, meaning stronger Master nodes can receive more requests than weaker ones. HAProxy also performs TCP health checks. If a Master fails, HAProxy marks it as `DOWN` and continues forwarding traffic only to the available Masters.

The Master servers are stateless request routers. They receive client requests and forward them to the correct Worker. The Worker layer stores game and player-related data and executes the main operations. Each Worker also replicates data to its successor Worker, creating a replication ring.

The Reducer Server is separated from the Worker layer and is responsible for aggregation or reduce operations. The Random Generator Server is also separated and is responsible for generating random game outcomes during game execution.

The HAProxy monitoring page is available at:

```text
http://localhost:8404
```

The main client entrypoint is:

```text
localhost:4321
```
