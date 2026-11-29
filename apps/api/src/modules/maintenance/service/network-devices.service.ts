import {
  BadRequestException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { PrismaMaintenanceService } from '../../../database/database.module';
import { AuditService } from '../../audit/audit.service';
import { DevicesService } from '../../inventory/service/devices.service';
import { CreateNetworkDeviceDto } from '../dto/create-network-device.dto';
import { MaintenanceUsersService } from './maintenance-users.service';

@Injectable()
export class NetworkDevicesService {
  constructor(
    private readonly prisma: PrismaMaintenanceService,
    private readonly audit: AuditService,
    private readonly users: MaintenanceUsersService,
    private readonly inventoryDevices: DevicesService,
  ) {}

  async list() {
    const rows = await this.prisma.networkDevice.findMany({
      include: { _count: { select: { changeLogs: true } } },
      orderBy: [{ updatedAt: 'desc' }],
    });
    const userIds = rows.map((r) => r.createdByUserId);
    const users = await this.users.loadMap(userIds);
    return rows.map(({ _count, ...r }) => ({
      ...r,
      changeLogsCount: _count.changeLogs,
      createdBy: this.users.brief(users, r.createdByUserId),
    }));
  }

  async get(id: string) {
    const row = await this.prisma.networkDevice.findUnique({
      where: { id },
      include: {
        changeLogs: { orderBy: [{ occurredAt: 'desc' }, { createdAt: 'desc' }] },
      },
    });
    if (!row) throw new NotFoundException('الجهاز غير موجود');

    const userIds = [
      row.createdByUserId,
      ...row.changeLogs.map((l) => l.recordedByUserId),
    ];
    const users = await this.users.loadMap(userIds);
    return {
      ...row,
      createdBy: this.users.brief(users, row.createdByUserId),
      changeLogs: row.changeLogs.map((l) => ({
        ...l,
        recordedBy: this.users.brief(users, l.recordedByUserId),
      })),
    };
  }

  async create(dto: CreateNetworkDeviceDto, actorId: string) {
    const code = dto.code.trim();
    const type = dto.type.trim();
    const serial = dto.serial.trim();
    const model = (dto.model ?? '').trim();
    const ipAddress = (dto.ipAddress ?? '').trim();
    const notes = (dto.notes ?? '').trim();

    const dupCode = await this.prisma.networkDevice.findUnique({
      where: { code },
    });
    if (dupCode) throw new BadRequestException('المعرف مستخدم مسبقاً');

    const dupSerial = await this.prisma.networkDevice.findUnique({
      where: { serial },
    });
    if (dupSerial) {
      throw new BadRequestException('الرقم التسلسلي مسجّل مسبقاً');
    }

    const device = await this.prisma.networkDevice.create({
      data: {
        code,
        type,
        model,
        serial,
        ipAddress,
        notes,
        createdByUserId: actorId,
      },
    });

    try {
      const inventoryDevice =
        await this.inventoryDevices.registerInstalledFromMaintenance(
          {
            maintenanceDeviceId: device.id,
            code,
            type,
            model,
            serial,
            ipAddress,
            notes,
          },
          actorId,
        );

      await this.prisma.networkDevice.update({
        where: { id: device.id },
        data: { inventoryDeviceId: inventoryDevice.id },
      });
    } catch (err) {
      await this.prisma.networkDevice.delete({ where: { id: device.id } });
      throw err;
    }

    await this.audit.log({
      actorId,
      action: 'create',
      resource: 'maintenance.network_device',
      resourceId: device.id,
      metadata: { code, type, serial },
    });

    return this.get(device.id);
  }
}
