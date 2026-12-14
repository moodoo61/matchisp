CREATE TABLE IF NOT EXISTS "android_push_devices" (
  "id" UUID NOT NULL,
  "deviceId" TEXT NOT NULL,
  "appVersion" TEXT NOT NULL DEFAULT '',
  "lastSeenAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "android_push_devices_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX IF NOT EXISTS "android_push_devices_deviceId_key"
  ON "android_push_devices"("deviceId");

CREATE TABLE IF NOT EXISTS "android_push_messages" (
  "id" UUID NOT NULL,
  "title" TEXT NOT NULL,
  "body" TEXT NOT NULL,
  "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "actorId" TEXT,
  CONSTRAINT "android_push_messages_pkey" PRIMARY KEY ("id")
);

CREATE INDEX IF NOT EXISTS "android_push_messages_createdAt_idx"
  ON "android_push_messages"("createdAt");
