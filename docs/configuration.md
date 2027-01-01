# Configuration

`springboot4-dotenv` automatically loads `.env` at startup. Credentials come from environment variables. The other settings are in `src/main/resources`:

| File | Content |
|---|---|
| [`application.yml`](../src/main/resources/application.yml) | What is the same everywhere |
| [`application-dev.yml`](../src/main/resources/application-dev.yml) | Your own machine: local database and website, VNPay sandbox, port `8080`. Used when no profile is set |
| [`application-prod.yml`](../src/main/resources/application-prod.yml) | The server: addresses from environment variables, port `8082`. Set `SPRING_PROFILES_ACTIVE=prod` |

Tests use [`application-test.yml`](../src/test/resources/application-test.yml).

## Environment variables

| Variable | Purpose |
|---|---|
| `JWT_SECRET` | Secret signing key for HS256 JWT tokens |
| `MFA_ENCRYPTION_KEY` | 32 random bytes in Base64, used to encrypt authenticator app secrets. Back it up: if it is lost, nobody with MFA can log in |
| `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | PostgreSQL login |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | SMTP login (Gmail TLS, port `587`) for account emails and notifications |
| `MEDIA_S3_REGION`, `MEDIA_S3_BUCKET`, `MEDIA_PUBLIC_BASE_URL` | S3 bucket for images, files and videos, and the address of its CloudFront distribution |
| `MEDIA_CLOUDFRONT_KEY_PAIR_ID`, `MEDIA_CLOUDFRONT_PRIVATE_KEY` | Sign the links for watching videos. The private key (RSA, PKCS#8) is Base64 on one line |
| `MEDIA_VIDEO_LINK_TTL` | Optional. How long a watch link works, default `4h` |
| `OUTBOUND_IDENTITY_CLIENT_ID`, `OUTBOUND_IDENTITY_CLIENT_SECRET` | Google OAuth2 client |
| `PAYMENT_VNPAY_TMN_CODE`, `PAYMENT_VNPAY_SECRET_KEY` | VNPay merchant code and signing key |
| `PAYMENT_SEPAY_API_KEY`, `PAYMENT_SEPAY_BANK`, `PAYMENT_SEPAY_ACCOUNT_NUMBER`, `PAYMENT_SEPAY_ACCOUNT_NAME` | Key that SePay sends with its webhook, and the bank account for transfers |
| `UI_URL` | Address of the website, used in emails and to return from Google, GitHub and VNPay. **Required with `prod`**. Default with `dev`: `http://localhost:3000` |
| `UI_INSTRUCTOR_URL`, `UI_ADMIN_URL` | Addresses of the instructor and admin sites. Each site signs in only its own accounts, so these and `UI_URL` must be different and have no path. **Required with `prod`**. Defaults with `dev`: `http://instructor.localhost:3000`, `http://admin.localhost:3000` |
| `SPRING_DATASOURCE_URL` | **Required with `prod`**. Address of the database, for example `jdbc:postgresql://elearning-db:5432/elearning` |
| `PAYMENT_VNPAY_URL`, `PAYMENT_VNPAY_QUERY_URL` | **Required with `prod`**. VNPay's payment page and its API for asking about payments. Both must be from the same environment, sandbox or production |
| `UI_LINK_MY_COURSES`, `UI_LINK_STUDENT_QUESTION`, `UI_LINK_INSTRUCTOR_QUESTION`, `UI_LINK_INSTRUCTOR_COURSE`, `UI_LINK_ADMIN_PAYMENTS` | Optional. Where the button of each notification email leads, see below. Default: `UI_URL` |
| `LOG_FILE` | Optional. Also writes logs to this file, for example `logs/elearning.log` |

## Docker image

Every merge into `dev` runs all tests and then pushes the image `<DOCKER_USERNAME>/elearning-be` to Docker Hub, for `linux/amd64` and `linux/arm64`. The workflow is [`cicd.yml`](../.github/workflows/cicd.yml).

| Tag | Meaning |
|---|---|
| `latest` | The newest commit of `dev` that passed the tests |
| `sha-<commit>` | One version, with the first 7 characters of its commit, for example `sha-fe8c63e` |

The workflow logs in with two secrets from the GitHub repository settings: `DOCKER_USERNAME`, and `DOCKER_ACCESS_TOKEN`, a Docker Hub access token that can read and write.

## Links in emails

The links in emails can contain placeholders, for example `UI_LINK_STUDENT_QUESTION=https://example.com/learn/{course_slug}?question={question_id}`:

| Variable | Email | Placeholders |
|---|---|---|
| `UI_LINK_MY_COURSES` | Purchase completed | None |
| `UI_LINK_STUDENT_QUESTION` | New answer, to a student | `{course_slug}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_QUESTION` | New question or answer, to the course owner | `{course_id}`, `{lecture_id}`, `{question_id}` |
| `UI_LINK_INSTRUCTOR_COURSE` | Course reviewed | `{course_id}` |
| `UI_LINK_ADMIN_PAYMENTS` | Payment needs an admin | `{kind}` |

## Media storage on AWS

[`infra/aws/media-storage.yml`](../infra/aws/media-storage.yml) creates the bucket and the CloudFront distribution. Images and files are public, videos need a signed link. Create the keys and the stack in Bash:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
openssl pkey -in private.pem -pubout -out public.pem
aws cloudformation deploy --stack-name elearning-media --template-file infra/aws/media-storage.yml \
  --capabilities CAPABILITY_IAM \
  --parameter-overrides UiOrigin=http://localhost:3000 VideoPublicKey="$(cat public.pem)"
```

- The outputs of the stack are the values for the variables above. Attach the policy in `ApiPolicyArn` to the user or role that runs the API, which finds its AWS login by itself (a local profile or an IAM role).
- Value for `MEDIA_CLOUDFRONT_PRIVATE_KEY`: `openssl pkcs8 -topk8 -nocrypt -in private.pem -outform DER | base64 -w0`. Keep `private.pem` out of the repository.
- **Without an AWS account,** put any text into these variables, and an `https://` address into `MEDIA_PUBLIC_BASE_URL`. The app starts, but uploads and videos do not work.
