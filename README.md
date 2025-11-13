# Readme

## 1. Overview
This project implements a TCP-based load balancer in java which distributes client requests to multiple backend servers using a round-robin technique. Project also included a health monitoring system which continuously checks the status of each backend server in pool. Additionally, the project provides a mock backend server to simulate real backend services for testing purposes.

## 2. Features
- Round-robin load balancing across multiple backend servers.
- Continous Health monitoring of backend servers with automatic routing to only healthy servers.
- Connection handling with timeout and proxying of TCP requests/responses.
- Mock backend servers for testing.
- Thread-safe and scalable architecture.

## 3. Project Structure
- LoadBalancer.java
- MockBackend.java

## 4. Requirements
- Java 8 or higher
- Any IDE or command-line environment supporting Java compilation

## 5. How to Run

### Step 1: Compile java files
```
javac -d bin src*.java
```
(open till src) This will create a bin folder for .class files

### Step 2: Run multiple instances of MockBackend on different ports:
Terminal 1: 
```
java -cp bin MockBackend 8081
```
Terminal 2: 
```
java -cp bin MockBackend 8082
```
Terminal 3: 
```
java -cp bin MockBackend 8083
```
Above commands run all the backend servers in mentioned ports

### Step 3: Run LoadBalancer:
Terminal 4: 
```
java -cp bin LoadBalancer
```

once you enter above command you see loadbalncer is started in port 8080 which is ready to accept requests loadbalancer does initial check to find active backend servers

Type any message, and you should receive a response from one of the backend servers.

## 6. Configuration
**LoadBalancer Configuration:**

- `LOADBALANCE_PORT = 8080` – Port for client requests
- `BACKEND_PORTS = {8081, 8082, 8083}` – Assumed Backend server ports
- `HEALTH_CHECK_INTERVAL_MS = 5000` – Health check interval
- `HEALTH_CHECK_CONNECT_TIMEOUT_MS = 1000` – Health check timeout
- `BACKEND_CONNECT_TIMEOUT_MS = 2000` – Connection timeout to backend
- `SOCKET_READ_TIMEOUT_MS = 60000` – Socket read timeout

*Note:* Backend host is currently set to localhost.

## 7. How it Works

### Health Monitoring:
- The HealthMonitor thread checks all backend servers every 5 seconds.
- Servers that fail health checks are marked as down and skipped by the load balancer.

### Load Balancing:
- Uses a round-robin technique to select the next available healthy backend server.
- If all backend servers are down, incoming client connections are closed.

### Request Routing:
- Client requests are proxied to the selected backend server.
- Responses from the backend are sent back to the client.

### Concurrency:
- Each client connection is handled in a separate thread.
- Connections between client and backend are proxied using two threads per connection (client → backend, backend → client).

## 8. Example Output LoadBalancer
```
[Info] Initializing the Load Balancer...

[Info] initial health check of all ports num's... [Ok] localhost:8081 [Healthy] is reachable [Ok] localhost:8082 [Healthy] is reachable [Ok] localhost:8083 [Healthy] is reachable

[Info] Load Balancer listening on port num>>>8080.... [HealthMonitoring] Health check service started... [Health-Monitoring] Current statuses: localhost:8081 [Healthy]; localhost:8082 [Healthy]; localhost:8083 [Healthy] [Health-Monitoring] Current statuses: localhost:8081 [Healthy]; localhost:8082 [Healthy]; localhost:8083 [Healthy]

[Route ] Routing client to : localhost:8081 [Healthy] [Route ] Routing client to : localhost:8082 [Healthy]
```

## 9. Example Output Mockbackend
**MockBackend Logs:**

```
java -cp bin MockBackend 8081 [Info]
MockBackend listening on port num 8081
```

## 10. How to test?
use curl command in cmd prompt

```
curl localhost:8080
```
You can also use browser , but sometimes browser may retry doing multiple hits so u may see the next available port logs too in Loadbalancer
Do multiple requests to observe which backend port (8081, 8082, or 8083) is being used in the LoadBalancer logs in a round-robin manner.
You can stop (kill) one of the backend servers to see how the logs reflect the change, then re-add the server to the pool to verify that it becomes active again.

## 11. Why this approach:
We could also use a different approach with Maven and Spring, but I feel this method is easier and simpler to understand. It’s suitable for a take-home test and avoids unnecessary complexity, so I’ve chosen to go with this approach.



 
