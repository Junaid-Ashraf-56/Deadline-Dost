# Deadline Dost backend

The backend is an AWS SAM Python 3.12 Lambda behind an HTTPS API Gateway HTTP API. The Gemini
credential is read only by the backend from `GEMINI_API_KEY`; it is never sent to or packaged in
the Flutter app.

## Run locally

1. Copy `backend/.env.example` to `backend/.env` and set your Gemini key there. This file is
   ignored by Git; do not commit it.
2. From the repository root, create a virtual environment and install backend dependencies:

   ```sh
   python3 -m venv backend/.venv
   backend/.venv/bin/python -m pip install -r backend/requirements-dev.txt
   ```

3. Install AWS SAM CLI and Docker, then run `backend/.venv/bin/python backend/run_local.py` from the
   repository root (or `.venv/bin/python run_local.py` from this directory).
4. The local API listens on `http://127.0.0.1:3000`. Test it with:

   ```sh
   curl -X POST http://127.0.0.1:3000/extract \
     -H 'Content-Type: application/json' \
     -d '{"text":"Database quiz tomorrow","sentAt":"2026-11-28T21:00:00+05:00"}'
   ```

The runner reads `.env` itself and passes the key to SAM through a private temporary environment
file. The key is not included in the shell command or SAM arguments.

## Deploy

1. In AWS Secrets Manager, create a **plain-text** secret containing only the Gemini API key. Keep
   the secret in the same AWS account and region as the stack.
2. Build and deploy from the `backend/` directory:

   ```sh
   sam build
   sam deploy --guided
   ```

   Supply the secret ARN as the `GeminiApiKeySecretArn` parameter. Do not pass the Gemini key as a
   command-line parameter. The stack creates an HTTPS HTTP API with a 5-request/second stage limit,
   a burst limit of 10, a 25-second Lambda timeout, a concurrency cap of 5, and 30-day API access
   logs. The stack output `ApiBaseUrl` is the public base URL; append `/extract` for extraction.

3. Keep the stack output URL for the Flutter release build. Do not use a placeholder URL.

The current endpoint is anonymous, so gateway throttling and the Lambda concurrency cap are suitable
only for a small beta; they do not provide per-student quotas or identity. For an open public
release, the recommended next step is a Cognito User Pool with an API Gateway JWT authorizer, then
per-account quotas enforced by the backend. Monitor API Gateway access logs and Lambda `Invocations`,
`Errors`, `Throttles`, and `Duration` metrics, and set budget and usage alerts in AWS.

## Flutter endpoint configuration

From the repository root, for a local physical-device test, start the API, then run
`adb reverse tcp:3000 tcp:3000` and build the Samsung-compatible arm64 debug APK with:

```sh
adb devices
adb -s <DEVICE_SERIAL> reverse tcp:3000 tcp:3000
cd app
flutter build apk --debug --target-platform=android-arm64 \
  --dart-define=API_BASE_URL=http://127.0.0.1:3000
cd ..
adb -s <DEVICE_SERIAL> install -r app/build/app/outputs/flutter-apk/app-debug.apk
```

Open Deadline Dost, enable the WhatsApp groups to monitor, then send a test message containing
multiple tasks or submit one from Paste. Inspect background processing with:

```sh
adb -s <DEVICE_SERIAL> logcat -s WaListener:D InboxWorker:D
```

For release, use the deployed HTTPS base URL:

```sh
cd app
flutter build apk --release --dart-define=API_BASE_URL=https://YOUR-DEPLOYED-API-BASE-URL
```

The URL is public configuration, not a secret. Never put the Gemini key in Flutter source or
`--dart-define`. Ordinary users only enable their WhatsApp groups; they do not configure a backend.

## Verify

Run backend tests from the repository root:

```sh
backend/.venv/bin/python -m pytest backend/tests
```

The provider tests use mocked HTTP responses; run a local request with your own backend key to
verify live Gemini connectivity. AWS deployment and a real-device extraction should be verified
before describing a release as production-ready.
