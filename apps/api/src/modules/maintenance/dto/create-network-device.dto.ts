import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { IsOptional, IsString, MinLength } from 'class-validator';

export class CreateNetworkDeviceDto {
  @ApiProperty({ description: 'المعرف' })
  @IsString()
  @MinLength(1)
  code!: string;

  @ApiProperty({ description: 'النوع' })
  @IsString()
  @MinLength(1)
  type!: string;

  @ApiPropertyOptional({ description: 'الموديل' })
  @IsOptional()
  @IsString()
  model?: string;

  @ApiProperty({ description: 'الرقم التسلسلي' })
  @IsString()
  @MinLength(1)
  serial!: string;

  @ApiPropertyOptional({ description: 'عنوان الـ IP' })
  @IsOptional()
  @IsString()
  ipAddress?: string;

  @ApiPropertyOptional()
  @IsOptional()
  @IsString()
  notes?: string;
}
