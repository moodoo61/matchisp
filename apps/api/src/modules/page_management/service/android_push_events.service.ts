import { Injectable } from '@nestjs/common';
import { PrismaNetworkPagesService } from '../../../database/database.module';
import { AuditService } from '../../audit/audit.service';
import { LoginBrandService } from './login_brand.service';
import {
  ANDROID_PUSH_EVENT_DEFAULTS,
  ANDROID_PUSH_EVENT_KEYS,
  fillBrand,
  type AndroidPushEventKey,
} from '../constants/android_push_events';
import type { UpdateAndroidPushEventDto } from '../dto/update-android-push-event.dto';

/** قوالب إشعارات الأحداث الافتراضية + تأكيد أن الجهاز على شبكة Match */
@Injectable()
export class AndroidPushEventsService {
  constructor(
    private readonly prisma: PrismaNetworkPagesService,
    private readonly audit: AuditService,
    private readonly brand: LoginBrandService,
  ) {}

  async listAdmin() {
    await this.ensureDefaults();
    return this.prisma.androidPushEvent.findMany({
      orderBy: { eventKey: 'asc' },
    });
  }

  async updateAll(items: UpdateAndroidPushEventDto[], actorId: string) {
    await this.ensureDefaults();
    const updated = [];
    for (const item of items) {
      const key = item.eventKey as AndroidPushEventKey;
      if (!ANDROID_PUSH_EVENT_KEYS.includes(key)) continue;
      const row = await this.prisma.androidPushEvent.update({
        where: { eventKey: key },
        data: {
          ...(item.title !== undefined ? { title: item.title.trim() } : {}),
          ...(item.body !== undefined ? { body: item.body.trim() } : {}),
          ...(item.enabled !== undefined ? { enabled: item.enabled } : {}),
        },
      });
      updated.push(row);
    }
    await this.audit.log({
      actorId,
      action: 'update',
      resource: 'page_management.android_push',
      resourceId: 'events',
    });
    return updated;
  }

  /**
   * نقطة تأكيد الشبكة: الوصول إليها من apiBase داخل match-config
   * يعني أن الجهاز على شبكة Match وليس أي واي فاي.
   */
  async hello() {
    await this.ensureDefaults();
    const brandName = await this.brandName();
    const rows = await this.prisma.androidPushEvent.findMany();
    const events: Record<
      string,
      { title: string; body: string; enabled: boolean }
    > = {};
    for (const row of rows) {
      events[row.eventKey] = {
        title: fillBrand(row.title, brandName),
        body: fillBrand(row.body, brandName),
        enabled: row.enabled,
      };
    }
    return {
      ok: true,
      network: 'match' as const,
      brandName,
      events,
    };
  }

  private async brandName() {
    const pub = await this.brand.getPublic().catch(() => ({ name: 'Match' }));
    return pub.name.trim() || 'Match';
  }

  private async ensureDefaults() {
    for (const key of ANDROID_PUSH_EVENT_KEYS) {
      const def = ANDROID_PUSH_EVENT_DEFAULTS[key];
      await this.prisma.androidPushEvent.upsert({
        where: { eventKey: key },
        create: { eventKey: key, title: def.title, body: def.body },
        update: {},
      });
    }
  }
}
