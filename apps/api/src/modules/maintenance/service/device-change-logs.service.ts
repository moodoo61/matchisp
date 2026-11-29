import { Injectable, NotFoundException } from '@nestjs/common';
import { PrismaMaintenanceService } from '../../../database/database.module';
import { AuditService } from '../../audit/audit.service';
import { CreateDeviceChangeLogDto } from '../dto/create-device-change-log.dto';
import { MaintenanceUsersService } from './maintenance-users.service';

@Injectable()
export class DeviceChangeLogsService {
  constructor(
    private readonly prisma: PrismaMaintenanceService,
    private readonly audit: AuditService,
    private readonly users: MaintenanceUsersService,
  ) {}

  async list(deviceId: string) {
    await this.assertDevice(deviceId);
    const rows = await this.prisma.deviceChangeLog.findMany({
      where: { deviceId },
      orderBy: [{ occurredAt: 'desc' }, { createdAt: 'desc' }],
    });
    const users = await this.users.loadMap(
      rows.map((r) => r.recordedByUserId),
    );
    return rows.map((r) => ({
      ...r,
      recordedBy: this.users.brief(users, r.recordedByUserId),
    }));
  }

  async create(
    deviceId: string,
    dto: CreateDeviceChangeLogDto,
    actorId: string,
  ) {
    await this.assertDevice(deviceId);
    const row = await this.prisma.deviceChangeLog.create({
      data: {
        deviceId,
        title: dto.title.trim(),
        occurredAt: dto.occurredAt,
        details: (dto.details ?? '').trim(),
        recordedByUserId: actorId,
      },
    });

    await this.audit.log({
      actorId,
      action: 'create',
      resource: 'maintenance.device_change_log',
      resourceId: row.id,
      metadata: { deviceId, title: row.title },
    });

    const users = await this.users.loadMap([actorId]);
    return {
      ...row,
      recordedBy: this.users.brief(users, actorId),
    };
  }

  private async assertDevice(deviceId: string) {
    const device = await this.prisma.networkDevice.findUnique({
      where: { id: deviceId },
      select: { id: true },
    });
    if (!device) throw new NotFoundException('الجهاز غير موجود');
  }
}
