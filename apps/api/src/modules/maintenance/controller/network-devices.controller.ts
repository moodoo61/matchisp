import {
  Body,
  Controller,
  Get,
  Param,
  ParseUUIDPipe,
  Post,
} from '@nestjs/common';
import { ApiBearerAuth, ApiTags } from '@nestjs/swagger';
import { PERMISSIONS } from '@isp/shared';
import {
  CurrentUser,
  RequireAnyPermission,
  RequirePermissions,
  type RequestUser,
} from '../../../common/guards';
import { CreateDeviceChangeLogDto } from '../dto/create-device-change-log.dto';
import { CreateNetworkDeviceDto } from '../dto/create-network-device.dto';
import { DeviceChangeLogsService } from '../service/device-change-logs.service';
import { NetworkDevicesService } from '../service/network-devices.service';

@ApiTags('maintenance-devices')
@ApiBearerAuth()
@Controller('maintenance/devices')
export class NetworkDevicesController {
  constructor(
    private readonly devices: NetworkDevicesService,
    private readonly changeLogs: DeviceChangeLogsService,
  ) {}

  @Get()
  @RequirePermissions(PERMISSIONS.MAINTENANCE_READ)
  list() {
    return this.devices.list();
  }

  @Get(':id')
  @RequirePermissions(PERMISSIONS.MAINTENANCE_READ)
  get(@Param('id', ParseUUIDPipe) id: string) {
    return this.devices.get(id);
  }

  @Post()
  @RequireAnyPermission(
    PERMISSIONS.MAINTENANCE_TRIAGE,
    PERMISSIONS.MAINTENANCE_SUPERVISE,
    PERMISSIONS.MAINTENANCE_EXECUTE,
  )
  create(
    @Body() dto: CreateNetworkDeviceDto,
    @CurrentUser() user: RequestUser,
  ) {
    return this.devices.create(dto, user.id);
  }

  @Get(':id/change-logs')
  @RequirePermissions(PERMISSIONS.MAINTENANCE_READ)
  listLogs(@Param('id', ParseUUIDPipe) id: string) {
    return this.changeLogs.list(id);
  }

  @Post(':id/change-logs')
  @RequireAnyPermission(
    PERMISSIONS.MAINTENANCE_TRIAGE,
    PERMISSIONS.MAINTENANCE_SUPERVISE,
    PERMISSIONS.MAINTENANCE_EXECUTE,
  )
  createLog(
    @Param('id', ParseUUIDPipe) id: string,
    @Body() dto: CreateDeviceChangeLogDto,
    @CurrentUser() user: RequestUser,
  ) {
    return this.changeLogs.create(id, dto, user.id);
  }
}
