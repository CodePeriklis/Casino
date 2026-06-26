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

```text
Manager / Android Player
        |
        v
HAProxy TCP Load Balancer :4321
        |
        +--> Master 0 :5001   weight 5
        +--> Master 1 :5002   weight 3
        +--> Master 2 :5003   weight 1
        |
        v
Workers
        |
        +--> Worker 0 :6000
        +--> Worker 1 :6001
        +--> Worker 2 :6002
        |
        +--> Reducer Server
        |
        +--> Random Generator Server
```
