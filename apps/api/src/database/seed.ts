import { hash } from 'bcrypt';
import { ALL_PERMISSIONS, PERMISSION_LABELS } from '@isp/shared';
import { PrismaClient, UserStatus } from '../../generated/core';

/** أدوار أُلغيت مع قسم الصيانة — تُفك عن المستخدمين وتُحذف في كل seed */
const REMOVED_ROLE_CODES = [
  'maintenance_manager',
  'maintenance_technician',
  'maintenance_desk',
] as const;

async function main() {
  const prisma = new PrismaClient();
  const username = process.env.SEED_ADMIN_USERNAME ?? 'admin';
  const password = process.env.SEED_ADMIN_PASSWORD ?? 'Admin@12345';
  const name = process.env.SEED_ADMIN_NAME ?? 'مدير النظام';

  for (const code of ALL_PERMISSIONS) {
    await prisma.permission.upsert({
      where: { code },
      update: { name: PERMISSION_LABELS[code] },
      create: {
        code,
        name: PERMISSION_LABELS[code],
        description: PERMISSION_LABELS[code],
      },
    });
  }

  // إزالة صلاحيات أُلغيت من الكود (مثل نظام المهام القديم)
  const allowed = new Set<string>(ALL_PERMISSIONS);
  const obsolete = await prisma.permission.findMany({
    where: { code: { notIn: [...allowed] } },
    select: { id: true, code: true },
  });
  if (obsolete.length) {
    await prisma.rolePermission.deleteMany({
      where: { permissionId: { in: obsolete.map((p) => p.id) } },
    });
    await prisma.permission.deleteMany({
      where: { id: { in: obsolete.map((p) => p.id) } },
    });
    // eslint-disable-next-line no-console
    console.log(
      `Removed obsolete permissions: ${obsolete.map((p) => p.code).join(', ')}`,
    );
  }

  const role = await prisma.role.upsert({
    where: { code: 'super_admin' },
    update: { name: 'مدير النظام', isSystem: true },
    create: {
      code: 'super_admin',
      name: 'مدير النظام',
      description: 'صلاحيات كاملة لكل الأقسام',
      isSystem: true,
    },
  });

  const permissions = await prisma.permission.findMany();
  for (const permission of permissions) {
    await prisma.rolePermission.upsert({
      where: {
        roleId_permissionId: {
          roleId: role.id,
          permissionId: permission.id,
        },
      },
      update: {},
      create: {
        roleId: role.id,
        permissionId: permission.id,
      },
    });
  }

  const removedRoles = await prisma.role.findMany({
    where: { code: { in: [...REMOVED_ROLE_CODES] } },
    select: { id: true, code: true },
  });
  if (removedRoles.length) {
    const roleIds = removedRoles.map((r) => r.id);
    await prisma.userRole.deleteMany({ where: { roleId: { in: roleIds } } });
    await prisma.rolePermission.deleteMany({
      where: { roleId: { in: roleIds } },
    });
    await prisma.role.deleteMany({ where: { id: { in: roleIds } } });
    // eslint-disable-next-line no-console
    console.log(
      `Removed roles: ${removedRoles.map((r) => r.code).join(', ')}`,
    );
  }

  const passwordHash = await hash(password, 12);
  const user = await prisma.user.upsert({
    where: { username },
    update: {
      name,
      passwordHash,
      status: UserStatus.ACTIVE,
    },
    create: {
      username,
      name,
      passwordHash,
      status: UserStatus.ACTIVE,
    },
  });

  await prisma.userRole.upsert({
    where: {
      userId_roleId: {
        userId: user.id,
        roleId: role.id,
      },
    },
    update: {},
    create: {
      userId: user.id,
      roleId: role.id,
    },
  });

  // eslint-disable-next-line no-console
  console.log(`Seeded admin user: ${username}`);
  await prisma.$disconnect();
}

main().catch(async (error) => {
  // eslint-disable-next-line no-console
  console.error(error);
  process.exit(1);
});
