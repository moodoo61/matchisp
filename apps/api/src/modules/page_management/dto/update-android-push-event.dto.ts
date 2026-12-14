import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { Type } from 'class-transformer';
import {
  ArrayMinSize,
  IsArray,
  IsBoolean,
  IsIn,
  IsOptional,
  IsString,
  MaxLength,
  MinLength,
  ValidateNested,
} from 'class-validator';
import { ANDROID_PUSH_EVENT_KEYS } from '../constants/android_push_events';

export class UpdateAndroidPushEventDto {
  @ApiProperty({ enum: ANDROID_PUSH_EVENT_KEYS })
  @IsIn([...ANDROID_PUSH_EVENT_KEYS])
  eventKey!: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  @MinLength(1)
  @MaxLength(80)
  title?: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  @MinLength(1)
  @MaxLength(500)
  body?: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsBoolean()
  enabled?: boolean;
}

export class UpdateAndroidPushEventsDto {
  @ApiProperty({ type: [UpdateAndroidPushEventDto] })
  @IsArray()
  @ArrayMinSize(1)
  @ValidateNested({ each: true })
  @Type(() => UpdateAndroidPushEventDto)
  events!: UpdateAndroidPushEventDto[];
}
