-- AlterTable
ALTER TABLE "device_units" ADD COLUMN "code" TEXT,
ADD COLUMN "deviceType" TEXT,
ADD COLUMN "model" TEXT,
ADD COLUMN "ipAddress" TEXT,
ADD COLUMN "maintenanceDeviceId" UUID;

-- CreateIndex
CREATE INDEX "device_units_maintenanceDeviceId_idx" ON "device_units"("maintenanceDeviceId");

-- CreateIndex
CREATE INDEX "device_units_code_idx" ON "device_units"("code");
