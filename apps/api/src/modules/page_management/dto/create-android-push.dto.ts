import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { IsOptional, IsString, MaxLength, MinLength } from 'class-validator';

export class CreateAndroidPushDto {
  @ApiProperty()
  @IsString()
  @MinLength(1)
  @MaxLength(80)
  title!: string;

  @ApiProperty()
  @IsString()
  @MinLength(1)
  @MaxLength(500)
  body!: string;
}

export class RegisterAndroidDeviceDto {
  @ApiProperty()
  @IsString()
  @MinLength(8)
  @MaxLength(80)
  deviceId!: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  @MaxLength(32)
  appVersion?: string;
}

export class AckAndroidPushDto {
  @ApiProperty()
  @IsString()
  @MinLength(8)
  @MaxLength(80)
  deviceId!: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  after?: string;
}
