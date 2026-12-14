import { Injectable } from '@nestjs/common';
import { PrismaNetworkPagesService } from '../../../database/database.module';
import { AuditService } from '../../audit/audit.service';
import { CreateAndroidPushDto } from '../dto/create-android-push.dto';

@Injectable()
export class AndroidPushService {
  constructor(
    private readonly prisma: PrismaNetworkPagesService,
    private readonly audit: AuditService,
  ) {}

  listAdmin(limit = 40) {
    return this.prisma.androidPushMessage.findMany({
      orderBy: { createdAt: 'desc' },
      take: limit,
    });
  }

  deviceCount() {
    return this.prisma.androidPushDevice.count();
  }

  async send(dto: CreateAndroidPushDto, actorId: string) {
    const item = await this.prisma.androidPushMessage.create({
      data: {
        title: dto.title.trim(),
        body: dto.body.trim(),
        actorId,
      },
    });
    await this.audit.log({
      actorId,
      action: 'create',
      resource: 'page_management.android_push',
      resourceId: item.id,
    });
    return item;
  }

  async register(deviceId: string, appVersion = '') {
    const id = deviceId.trim();
    return this.prisma.androidPushDevice.upsert({
      where: { deviceId: id },
      create: { deviceId: id, appVersion: appVersion.trim() },
      update: { appVersion: appVersion.trim(), lastSeenAt: new Date() },
    });
  }

  async pending(deviceId: string, afterIso?: string) {
    const id = deviceId.trim();
    if (id.length < 8) return [];
    await this.register(id);
    const after = parseAfter(afterIso);
    const items = await this.prisma.androidPushMessage.findMany({
      where: after ? { createdAt: { gt: after } } : undefined,
      orderBy: { createdAt: 'asc' },
      take: 20,
    });
    return items.map((item) => ({
      id: item.id,
      title: item.title,
      body: item.body,
      createdAt: item.createdAt.toISOString(),
    }));
  }

  async ack(deviceId: string, afterIso?: string) {
    const after = parseAfter(afterIso) ?? new Date();
    await this.prisma.androidPushDevice.upsert({
      where: { deviceId: deviceId.trim() },
      create: {
        deviceId: deviceId.trim(),
        lastSeenAt: after,
      },
      update: { lastSeenAt: after },
    });
    return { ok: true };
  }
}

function parseAfter(raw?: string): Date | null {
  if (!raw?.trim()) return null;
  const d = new Date(raw);
  return Number.isNaN(d.getTime()) ? null : d;
}
