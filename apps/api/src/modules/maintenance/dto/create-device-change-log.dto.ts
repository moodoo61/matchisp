import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import { Type } from 'class-transformer';
import { IsDate, IsOptional, IsString, MinLength } from 'class-validator';

export class CreateDeviceChangeLogDto {
  @ApiProperty({ description: 'عنوان السجل' })
  @IsString()
  @MinLength(1)
  title!: string;

  @ApiProperty({ description: 'تاريخ الحدث' })
  @Type(() => Date)
  @IsDate()
  occurredAt!: Date;

  @ApiPropertyOptional({ description: 'التفاصيل' })
  @IsOptional()
  @IsString()
  details?: string;
}
