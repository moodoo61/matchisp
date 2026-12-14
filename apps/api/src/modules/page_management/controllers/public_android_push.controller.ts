import { Body, Controller, Get, Post, Query } from '@nestjs/common';
import { ApiTags } from '@nestjs/swagger';
import { Public } from '../../../common/guards';
import { AndroidPushService } from '../service/android_push.service';
import { AndroidPushEventsService } from '../service/android_push_events.service';
import {
  AckAndroidPushDto,
  RegisterAndroidDeviceDto,
} from '../dto/create-android-push.dto';

/** نقاط عامة لتطبيق أندرويد — تسجيل الجهاز وجلب الإشعارات */
@ApiTags('public-android-push')
@Controller('public/android-push')
export class PublicAndroidPushController {
  constructor(
    private readonly push: AndroidPushService,
    private readonly events: AndroidPushEventsService,
  ) {}

  @Public()
  @Get('hello')
  hello() {
    return this.events.hello();
  }

  @Public()
  @Post('register')
  register(@Body() dto: RegisterAndroidDeviceDto) {
    return this.push.register(dto.deviceId, dto.appVersion);
  }

  @Public()
  @Get('pending')
  pending(
    @Query('deviceId') deviceId: string,
    @Query('after') after?: string,
  ) {
    return this.push.pending(deviceId ?? '', after);
  }

  @Public()
  @Post('ack')
  ack(@Body() dto: AckAndroidPushDto) {
    return this.push.ack(dto.deviceId, dto.after);
  }
}
