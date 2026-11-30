import { Controller, Get, Query } from '@nestjs/common';
import { ApiTags } from '@nestjs/swagger';
import { Public } from '../../../common/guards';
import { QueryPublicAgentsDto } from '../dto/query-public-agents.dto';
import { AgentsService } from '../service/agents.service';

/** نقطة عامة لنقاط المبيعات / الوكلاء — متوافقة مع سكربت العميل */
@ApiTags('public-login-agents')
@Controller('public/login/agents')
export class PublicAgentsController {
  constructor(private readonly agents: AgentsService) {}

  @Public()
  @Get()
  list(@Query() query: QueryPublicAgentsDto) {
    return this.agents.listPublic(query.lat, query.lng);
  }
}
