import {
  BadRequestException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { PrismaInventoryService } from '../../../database/database.module';
import { AuditService } from '../../audit/audit.service';
import { MarkInstalledDto } from '../dto/mark-installed.dto';
import { RegisterInstalledDeviceDto } from '../dto/register-installed-device.dto';
import { InventoryUsersService } from './inventory-users.service';
import { WarehouseService } from './warehouse.service';

function itemCodeFromType(type: string) {
  const slug = type
    .trim()
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, '-')
    .replace(/^-|-$/g, '')
    .slice(0, 24);
  return `NET-${slug || 'DEVICE'}`;
}

@Injectable()
export class DevicesService {
  constructor(
    private readonly prisma: PrismaInventoryService,
    private readonly audit: AuditService,
    private readonly users: InventoryUsersService,
    private readonly warehouse: WarehouseService,
  ) {}

  async list(query: {
    itemId?: string;
    status?: string;
    holderUserId?: string;
    workOrderId?: string;
    q?: string;
  }) {
    const q = query.q?.trim();
    const rows = await this.prisma.deviceUnit.findMany({
      where: {
        ...(query.itemId ? { itemId: query.itemId } : {}),
        ...(query.status ? { status: query.status } : {}),
        ...(query.holderUserId ? { holderUserId: query.holderUserId } : {}),
        ...(query.workOrderId ? { workOrderId: query.workOrderId } : {}),
        ...(q
          ? {
              OR: [
                { serial: { contains: q, mode: 'insensitive' } },
                { code: { contains: q, mode: 'insensitive' } },
                { deviceType: { contains: q, mode: 'insensitive' } },
                { ipAddress: { contains: q, mode: 'insensitive' } },
                { item: { name: { contains: q, mode: 'insensitive' } } },
                { item: { code: { contains: q, mode: 'insensitive' } } },
              ],
            }
          : {}),
      },
      include: { item: true },
      orderBy: [{ updatedAt: 'desc' }],
      take: 300,
    });
    return this.enrichMany(rows);
  }

  async get(id: string) {
    const row = await this.prisma.deviceUnit.findUnique({
      where: { id },
      include: { item: true },
    });
    if (!row) throw new NotFoundException('الجهاز غير موجود');
    const [enriched] = await this.enrichMany([row]);
    return enriched;
  }

  /**
   * تسجيل جهاز مركّب قادم من قسم الصيانة (بدون زيادة رصيد المخزن).
   */
  async registerInstalledFromMaintenance(
    dto: RegisterInstalledDeviceDto,
    actorId: string,
  ) {
    const serial = dto.serial.trim();
    const code = dto.code.trim();
    const type = dto.type.trim();
    const model = (dto.model ?? '').trim();
    const ipAddress = (dto.ipAddress ?? '').trim();

    const existingSerial = await this.prisma.deviceUnit.findUnique({
      where: { serial },
    });
    if (existingSerial) {
      throw new BadRequestException(
        `الرقم التسلسلي ${serial} مسجّل مسبقاً في المخزن`,
      );
    }

    const existingMaint = await this.prisma.deviceUnit.findFirst({
      where: { maintenanceDeviceId: dto.maintenanceDeviceId },
    });
    if (existingMaint) {
      throw new BadRequestException('الجهاز مزامَن مسبقاً مع المخزن');
    }

    const wh = await this.warehouse.getOrCreateMain();
    const itemCode = itemCodeFromType(type);

    const device = await this.prisma.$transaction(async (tx) => {
      let item = await tx.item.findUnique({ where: { code: itemCode } });
      if (!item) {
        item = await tx.item.create({
          data: {
            code: itemCode,
            name: type,
            kind: 'serialized',
            unit: 'قطعة',
            notes: 'صنف تلقائي لأجهزة الشبكة المركّبة',
          },
        });
        await tx.stockBalance.create({
          data: { warehouseId: wh.id, itemId: item.id, quantity: 0 },
        });
      }

      return tx.deviceUnit.create({
        data: {
          itemId: item.id,
          serial,
          status: 'installed',
          code,
          deviceType: type,
          model,
          ipAddress,
          maintenanceDeviceId: dto.maintenanceDeviceId,
          notes: (dto.notes ?? '').trim(),
        },
        include: { item: true },
      });
    });

    await this.audit.log({
      actorId,
      action: 'register_installed',
      resource: 'inventory.device',
      resourceId: device.id,
      metadata: {
        serial: device.serial,
        code: device.code,
        maintenanceDeviceId: dto.maintenanceDeviceId,
      },
    });

    const [enriched] = await this.enrichMany([device]);
    return enriched;
  }

  async markInstalled(id: string, dto: MarkInstalledDto, actorId: string) {
    const device = await this.prisma.deviceUnit.findUnique({ where: { id } });
    if (!device) throw new NotFoundException('الجهاز غير موجود');
    if (device.status !== 'issued' && device.status !== 'in_stock') {
      throw new BadRequestException(
        'التركيب متاح للجهاز المصروف أو الموجود في المخزن',
      );
    }

    const updated = await this.prisma.deviceUnit.update({
      where: { id },
      data: {
        status: 'installed',
        installedAssetId: dto.installedAssetId,
        holderUserId: null,
        notes: dto.notes?.trim()
          ? `${device.notes}\n${dto.notes.trim()}`.trim()
          : device.notes,
      },
      include: { item: true },
    });

    await this.audit.log({
      actorId,
      action: 'install',
      resource: 'inventory.device',
      resourceId: id,
      metadata: {
        serial: device.serial,
        installedAssetId: dto.installedAssetId,
      },
    });

    const [enriched] = await this.enrichMany([updated]);
    return enriched;
  }

  async markFaulty(id: string, actorId: string) {
    const device = await this.prisma.deviceUnit.findUnique({ where: { id } });
    if (!device) throw new NotFoundException('الجهاز غير موجود');
    if (device.status === 'scrapped') {
      throw new BadRequestException('الجهاز مستبعد مسبقاً');
    }

    const updated = await this.prisma.deviceUnit.update({
      where: { id },
      data: { status: 'faulty', holderUserId: null },
      include: { item: true },
    });

    await this.audit.log({
      actorId,
      action: 'faulty',
      resource: 'inventory.device',
      resourceId: id,
      metadata: { serial: device.serial },
    });

    const [enriched] = await this.enrichMany([updated]);
    return enriched;
  }

  private async enrichMany(
    rows: Array<{
      id: string;
      itemId: string;
      serial: string;
      status: string;
      holderUserId: string | null;
      workOrderId: string | null;
      installedAssetId: string | null;
      code?: string | null;
      deviceType?: string | null;
      model?: string | null;
      ipAddress?: string | null;
      maintenanceDeviceId?: string | null;
      notes: string;
      createdAt: Date;
      updatedAt: Date;
      item: {
        id: string;
        code: string;
        name: string;
        kind: string;
      };
    }>,
  ) {
    const userIds = rows.flatMap((r) =>
      r.holderUserId ? [r.holderUserId] : [],
    );
    const users = await this.users.loadMap(userIds);
    return rows.map((r) => ({
      id: r.id,
      itemId: r.itemId,
      serial: r.serial,
      status: r.status,
      holderUserId: r.holderUserId,
      workOrderId: r.workOrderId,
      installedAssetId: r.installedAssetId,
      code: r.code ?? null,
      deviceType: r.deviceType ?? null,
      model: r.model ?? null,
      ipAddress: r.ipAddress ?? null,
      maintenanceDeviceId: r.maintenanceDeviceId ?? null,
      notes: r.notes,
      createdAt: r.createdAt,
      updatedAt: r.updatedAt,
      item: r.item,
      holder: this.users.brief(users, r.holderUserId),
    }));
  }
}
