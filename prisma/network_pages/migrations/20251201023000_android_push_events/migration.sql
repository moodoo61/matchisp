CREATE TABLE IF NOT EXISTS "android_push_events" (
  "id" UUID NOT NULL,
  "eventKey" TEXT NOT NULL,
  "title" TEXT NOT NULL,
  "body" TEXT NOT NULL,
  "enabled" BOOLEAN NOT NULL DEFAULT true,
  "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "android_push_events_pkey" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX IF NOT EXISTS "android_push_events_eventKey_key"
  ON "android_push_events"("eventKey");

INSERT INTO "android_push_events" ("id", "eventKey", "title", "body", "enabled", "updatedAt")
VALUES
  (
    gen_random_uuid(),
    'on_network',
    'شبكة {brand}',
    'أنت متصل بشبكة {brand}، يرجى تسجيل الدخول',
    true,
    CURRENT_TIMESTAMP
  ),
  (
    gen_random_uuid(),
    'switch_user',
    'تبديل مستخدم',
    'تم تسجيل الخروج. يمكنك إدخال مستخدم أو كرت آخر على شبكة {brand}.',
    true,
    CURRENT_TIMESTAMP
  ),
  (
    gen_random_uuid(),
    'disconnect',
    'إلى اللقاء',
    'شكراً لاستخدامك شبكتنا، ننتظر عودتك',
    true,
    CURRENT_TIMESTAMP
  )
ON CONFLICT ("eventKey") DO NOTHING;
