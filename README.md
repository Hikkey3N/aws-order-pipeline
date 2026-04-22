# AWS Event-Driven Order Processing Pipeline

A cloud-native, event-driven order processing system built on AWS. Demonstrates asynchronous message processing with SQS, pub/sub notifications with SNS, and serverless compute with Lambda (Java 21).

## Architecture

```
┌─────────┐     POST /orders      ┌──────────────────┐
│ Client  │ ──────────────────► │ API Gateway      │
└─────────┘                      └────────┬─────────┘
                                          │
                                          ▼
                                 ┌──────────────────┐
                                 │ SubmitOrder      │  Lambda (Java 21)
                                 │ Function         │  • validates input
                                 └────────┬─────────┘  • generates orderId
                                          │             • returns 202 immediately
                                          │ SendMessage
                                          ▼
                                 ┌──────────────────┐
                                 │   SQS Queue      │  orders-queue
                                 │                  │  DLQ after 3 retries
                                 └────────┬─────────┘
                                          │ Triggers (batch size 5)
                                          ▼
                                 ┌──────────────────┐
                                 │ ProcessOrder     │  Lambda (Java 21)
                                 │ Function         │  • saves to DynamoDB
                                 └────┬──────┬──────┘  • CONFIRMED or FAILED
                                      │      │          • partial batch failures
                                      ▼      ▼
                              ┌────────┐  ┌──────┐
                              │Dynamo  │  │ SNS  │  Publish notification
                              │  DB    │  │Topic │  (email / future consumers)
                              └────────┘  └──────┘

GET /orders/{orderId}
       └──► GetOrderStatus Function ──► DynamoDB
```

### Key AWS Services

| Service | Role |
|---|---|
| **API Gateway** | HTTP REST interface — accepts order submissions |
| **Lambda (Java 21)** | Business logic — three functions, each with one responsibility |
| **SQS** | Decouples submission from processing; built-in retry + DLQ |
| **DynamoDB** | Stores order records with status history |
| **SNS** | Publishes notifications to email (or future subscribers) |
| **AWS SAM** | Infrastructure as Code |
| **GitHub Actions** | CI/CD pipeline (Amazon Corretto JDK, matches Lambda runtime) |

## API

### Submit an Order
```
POST /orders
Content-Type: application/json

{
  "customerId": "cust-123",
  "items": [
    { "productId": "p-001", "productName": "Laptop", "quantity": 1, "unitPrice": 999.99 },
    { "productId": "p-002", "productName": "Mouse",  "quantity": 2, "unitPrice": 29.99  }
  ],
  "notes": "Express delivery please"
}
```

Response `202 Accepted`:
```json
{
  "orderId":     "550e8400-e29b-41d4-a716-446655440000",
  "status":      "PENDING",
  "totalAmount": 1059.97,
  "message":     "Order received. Processing will begin shortly."
}
```

### Get Order Status
```
GET /orders/{orderId}
```

Response `200 OK`:
```json
{
  "orderId":    "550e8400-...",
  "customerId": "cust-123",
  "status":     "CONFIRMED",
  "totalAmount": 1059.97,
  "createdAt":  "2024-06-01T10:00:00Z",
  "updatedAt":  "2024-06-01T10:00:03Z"
}
```

### Order Status Flow

```
PENDING  ──►  PROCESSING  ──►  CONFIRMED
                             └──►  FAILED (with failureReason)
```

## Running the Tests

### Prerequisites
- Java 21+ (`java -version`)
- Maven 3.9+ (`mvn -version`)

### Install and test

```bash
# Run all tests
mvn test

# Run tests with coverage report (output: target/site/jacoco/index.html)
mvn clean verify

# Run a single test class
mvn test -Dtest=OrderServiceTest

# Run a specific test method
mvn test -Dtest=SubmitOrderHandlerTest#validOrder_returns202_andEnqueuesMessage
```

### Expected output

```
[INFO] Tests run: 24, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

### Test breakdown

| Class | Tests | What it covers |
|---|---|---|
| `OrderServiceTest` | 10 | Business logic — validation, total calculation, order preparation |
| `SubmitOrderHandlerTest` | 7 | API submission — valid/invalid input, SQS integration, response format |
| `ProcessOrderHandlerTest` | 6 | SQS processing — single/batch, failures, DLQ reporting, SNS notification |
| `GetOrderStatusHandlerTest` | 5 | Status retrieval — found/not found, missing params, CORS headers |

No real AWS calls are made. AWS SDK clients are injected via constructor and replaced with Mockito mocks in tests.

## Project Structure

```
aws-order-pipeline/
├── .github/workflows/ci-cd.yml        # GitHub Actions (build → test → deploy)
├── src/
│   ├── main/java/com/orderpipeline/
│   │   ├── handler/
│   │   │   ├── SubmitOrderHandler.java    # POST /orders
│   │   │   ├── ProcessOrderHandler.java   # SQS consumer
│   │   │   └── GetOrderStatusHandler.java # GET /orders/{id}
│   │   ├── model/
│   │   │   ├── Order.java
│   │   │   ├── OrderItem.java
│   │   │   └── OrderStatus.java           # PENDING | PROCESSING | CONFIRMED | FAILED
│   │   ├── repository/
│   │   │   └── OrderRepository.java       # DynamoDB CRUD
│   │   ├── service/
│   │   │   └── OrderService.java          # Validation + business logic
│   │   └── util/
│   │       ├── ApiGatewayResponse.java    # HTTP response helpers
│   │       ├── DynamoDbClientProvider.java
│   │       ├── SqsClientProvider.java
│   │       └── SnsClientProvider.java
│   └── test/java/com/orderpipeline/   # 24 tests, 0 real AWS calls
├── template.yaml                       # SAM IaC (all cloud resources)
├── pom.xml
└── Makefile
```

## Deploy to AWS

```bash
# Configure AWS CLI
aws configure   # region: eu-west-3

# Build and deploy
make deploy-dev

# Output includes the API URL, Queue URL, and SNS Topic ARN
```

Required GitHub secrets: `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `NOTIFICATION_EMAIL`

## Design Decisions

- **202 Accepted, not 201 Created** — the order is queued for async processing; the client should poll GET /orders/{id} for the final status
- **Partial batch failures (SQSBatchResponse)** — failed messages are retried individually without blocking the rest of the batch
- **Dead Letter Queue** — after 3 failed retries, messages land in the DLQ for inspection rather than being silently dropped
- **Constructor injection** — AWS SDK clients are injected so handlers are fully testable with Mockito without any real AWS credentials
- **Amazon Corretto JDK in CI** — same JDK distribution as the Lambda runtime, ensuring build/runtime parity

## License

MIT
