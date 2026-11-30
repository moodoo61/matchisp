/** ترتيب نقاط المبيعات: المنطقة الأقرب ثم الوكيل الأقرب */

export type GeoPoint = { latitude: number; longitude: number };

export type AgentForProximity = {
  region: string;
  latitude: number | null;
  longitude: number | null;
};

export type RegionLocation = {
  name: string;
  latitude: number | null;
  longitude: number | null;
};

export type RankedPublicAgent<T extends AgentForProximity> = {
  agent: T;
  distanceKm: number | null;
  regionDistanceKm: number | null;
  regionLatitude: number | null;
  regionLongitude: number | null;
};

const MISSING = Number.POSITIVE_INFINITY;

export function haversineKm(a: GeoPoint, b: GeoPoint): number {
  const earthKm = 6371;
  const dLat = toRad(b.latitude - a.latitude);
  const dLng = toRad(b.longitude - a.longitude);
  const sin =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(a.latitude)) *
      Math.cos(toRad(b.latitude)) *
      Math.sin(dLng / 2) ** 2;
  return 2 * earthKm * Math.asin(Math.min(1, Math.sqrt(sin)));
}

export function roundKm(km: number): number {
  return Math.round(km * 100) / 100;
}

export function asPoint(
  latitude?: number | null,
  longitude?: number | null,
): GeoPoint | null {
  if (latitude == null || longitude == null) return null;
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
  return { latitude, longitude };
}

export function rankPublicAgentsByProximity<T extends AgentForProximity>(
  agents: T[],
  regions: ReadonlyMap<string, RegionLocation>,
  origin: GeoPoint | null,
): Array<RankedPublicAgent<T>> {
  const regionMeta = buildRegionMeta(agents, regions, origin);

  const ranked = agents.map((agent) => {
    const meta = regionMeta.get(regionKey(agent.region));
    const agentPoint =
      asPoint(agent.latitude, agent.longitude) ??
      asPoint(meta?.latitude ?? null, meta?.longitude ?? null);
    const agentKm =
      origin && agentPoint ? haversineKm(origin, agentPoint) : MISSING;
    return {
      agent,
      distanceKm: finiteOrNull(agentKm),
      regionDistanceKm: meta?.distanceKm ?? null,
      regionLatitude: meta?.latitude ?? null,
      regionLongitude: meta?.longitude ?? null,
      regionRank: meta?.rank ?? MISSING,
      agentRank: agentKm,
    };
  });

  ranked.sort((a, b) => {
    if (a.regionRank !== b.regionRank) return a.regionRank - b.regionRank;
    if (a.agentRank !== b.agentRank) return a.agentRank - b.agentRank;
    return 0;
  });

  return ranked.map(
    ({
      agent,
      distanceKm,
      regionDistanceKm,
      regionLatitude,
      regionLongitude,
    }) => ({
      agent,
      distanceKm,
      regionDistanceKm,
      regionLatitude,
      regionLongitude,
    }),
  );
}

type RegionMeta = {
  latitude: number | null;
  longitude: number | null;
  distanceKm: number | null;
  rank: number;
};

function buildRegionMeta<T extends AgentForProximity>(
  agents: T[],
  regions: ReadonlyMap<string, RegionLocation>,
  origin: GeoPoint | null,
): Map<string, RegionMeta> {
  const grouped = new Map<string, T[]>();
  for (const agent of agents) {
    const key = regionKey(agent.region);
    const list = grouped.get(key);
    if (list) list.push(agent);
    else grouped.set(key, [agent]);
  }

  const out = new Map<string, RegionMeta>();
  for (const [key, list] of grouped) {
    const stored = regions.get(key) ?? regions.get(list[0]?.region.trim() ?? '');
    const storedPoint = asPoint(stored?.latitude, stored?.longitude);
    let nearestAgentKm = MISSING;
    for (const agent of list) {
      const p = asPoint(agent.latitude, agent.longitude);
      if (!origin || !p) continue;
      nearestAgentKm = Math.min(nearestAgentKm, haversineKm(origin, p));
    }
    const regionKm = origin && storedPoint ? haversineKm(origin, storedPoint) : MISSING;
    const rank = Number.isFinite(regionKm) ? regionKm : nearestAgentKm;
    out.set(key, {
      latitude: storedPoint?.latitude ?? null,
      longitude: storedPoint?.longitude ?? null,
      distanceKm: finiteOrNull(rank),
      rank,
    });
  }
  return out;
}

function regionKey(name: string) {
  return name.trim() || 'أخرى';
}

function finiteOrNull(km: number): number | null {
  return Number.isFinite(km) ? roundKm(km) : null;
}

function toRad(deg: number) {
  return (deg * Math.PI) / 180;
}
