import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { IsOptional, IsString, IsUUID, MinLength } from 'class-validator';

export class RegisterInstalledDeviceDto {
  @ApiProperty({ description: 'معرّف NetworkDevice في الصيانة' })
  @IsUUID()
  maintenanceDeviceId!: string;

  @ApiProperty({ description: 'المعرف التشغيلي' })
  @IsString()
  @MinLength(1)
  code!: string;

  @ApiProperty({ description: 'نوع الجهاز' })
  @IsString()
  @MinLength(1)
  type!: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  model?: string;

  @ApiProperty()
  @IsString()
  @MinLength(1)
  serial!: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  ipAddress?: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  notes?: string;
}
