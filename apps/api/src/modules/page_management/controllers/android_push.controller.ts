import { Body, Controller, Get, Post, Put } from '@nestjs/common';
import { ApiBearerAuth, ApiTags } from '@nestjs/swagger';
import { PERMISSIONS } from '@isp/shared';
import { AndroidPushService } from '../service/android_push.service';
import { AndroidPushEventsService } from '../service/android_push_events.service';
import { CreateAndroidPushDto } from '../dto/create-android-push.dto';
import { UpdateAndroidPushEventsDto } from '../dto/update-android-push-event.dto';
import {
  CurrentUser,
  RequirePermissions,
  type RequestUser,
} from '../../../common/guards';

@ApiTags('page-management-android-push')
@ApiBearerAuth()
@Controller('pages/android-push')
export class AndroidPushController {
  constructor(
    private readonly push: AndroidPushService,
    private readonly events: AndroidPushEventsService,
  ) {}

  @Get()
  @RequirePermissions(PERMISSIONS.PAGE_ANDROID_PUSH_READ)
  list() {
    return this.push.listAdmin();
  }

  @Get('devices')
  @RequirePermissions(PERMISSIONS.PAGE_ANDROID_PUSH_READ)
  async devices() {
    return { count: await this.push.deviceCount() };
  }

  @Post()
  @RequirePermissions(PERMISSIONS.PAGE_ANDROID_PUSH_CREATE)
  send(@Body() dto: CreateAndroidPushDto, @CurrentUser() user: RequestUser) {
    return this.push.send(dto, user.id);
  }

  @Get('events')
  @RequirePermissions(PERMISSIONS.PAGE_ANDROID_PUSH_READ)
  listEvents() {
    return this.events.listAdmin();
  }

  @Put('events')
  @RequirePermissions(PERMISSIONS.PAGE_ANDROID_PUSH_MANAGE)
  updateEvents(
    @Body() dto: UpdateAndroidPushEventsDto,
    @CurrentUser() user: RequestUser,
  ) {
    return this.events.updateAll(dto.events, user.id);
  }
}
