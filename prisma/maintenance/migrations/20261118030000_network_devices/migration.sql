-- CreateTable
CREATE TABLE "network_devices" (
    "id" UUID NOT NULL,
    "code" TEXT NOT NULL,
    "type" TEXT NOT NULL,
    "model" TEXT NOT NULL DEFAULT '',
    "serial" TEXT NOT NULL,
    "ipAddress" TEXT NOT NULL DEFAULT '',
    "inventoryDeviceId" UUID,
    "createdByUserId" UUID NOT NULL,
    "notes" TEXT NOT NULL DEFAULT '',
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "network_devices_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "device_change_logs" (
    "id" UUID NOT NULL,
    "deviceId" UUID NOT NULL,
    "title" TEXT NOT NULL,
    "occurredAt" TIMESTAMP(3) NOT NULL,
    "details" TEXT NOT NULL DEFAULT '',
    "recordedByUserId" UUID NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "device_change_logs_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "network_devices_code_key" ON "network_devices"("code");

-- CreateIndex
CREATE UNIQUE INDEX "network_devices_serial_key" ON "network_devices"("serial");

-- CreateIndex
CREATE INDEX "network_devices_type_idx" ON "network_devices"("type");

-- CreateIndex
CREATE INDEX "network_devices_ipAddress_idx" ON "network_devices"("ipAddress");

-- CreateIndex
CREATE INDEX "network_devices_createdByUserId_idx" ON "network_devices"("createdByUserId");

-- CreateIndex
CREATE INDEX "network_devices_inventoryDeviceId_idx" ON "network_devices"("inventoryDeviceId");

-- CreateIndex
CREATE INDEX "device_change_logs_deviceId_occurredAt_idx" ON "device_change_logs"("deviceId", "occurredAt");

-- CreateIndex
CREATE INDEX "device_change_logs_recordedByUserId_idx" ON "device_change_logs"("recordedByUserId");

-- AddForeignKey
ALTER TABLE "device_change_logs" ADD CONSTRAINT "device_change_logs_deviceId_fkey" FOREIGN KEY ("deviceId") REFERENCES "network_devices"("id") ON DELETE CASCADE ON UPDATE CASCADE;
