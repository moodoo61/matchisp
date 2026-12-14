'use client';

import { useEffect, useState } from 'react';
import { PERMISSIONS } from '@isp/shared';
import {
  PUBLIC_LOGIN_ENDPOINTS,
  deleteLoginService,
  listLoginServices,
  updateLoginService,
} from '@/features/page_management/api';
import { useCardFlag } from '@/features/page_management/hooks/useCardFlag';
import { usePermissions } from '@/lib/usePermissions';
import type { LoginService } from '@/features/page_management/types';
import {
  CardEnableToggle,
  CopyApiIcon,
  DataTable,
  IconButton,
  IconEdit,
  IconPlus,
  IconToggle,
  IconTrash,
  TaskCard,
  notifyMutation,
  useToast,
  type Column,
} from '@/shared/ui';
import { LoginServiceModal } from './LoginServiceModal';

export function LoginServicesCard() {
  const toast = useToast();
  const [items, setItems] = useState<LoginService[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [modal, setModal] = useState<LoginService | 'new' | null>(null);
  const flag = useCardFlag('login_services');
  const { can } = usePermissions();
  const canRead = can(PERMISSIONS.PAGE_LOGIN_SERVICES_READ);
  const canCreate = can(PERMISSIONS.PAGE_LOGIN_SERVICES_CREATE);
  const canUpdate = can(PERMISSIONS.PAGE_LOGIN_SERVICES_UPDATE);
  const canDelete = can(PERMISSIONS.PAGE_LOGIN_SERVICES_DELETE);
  const canToggle = can(PERMISSIONS.PAGE_LOGIN_SERVICES_TOGGLE);
  async function reload() {
    try {
      setItems(await listLoginServices());
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'خطأ');
    }
  }

  useEffect(() => {
    reload();
  }, []);

  if (!canRead) return null;

  const columns: Column<LoginService>[] = [
    {
      key: 'preview',
      header: 'الصورة',
      render: (row) => (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={row.imageUrl} alt="" className="table-thumb" />
      ),
    },
    {
      key: 'name',
      header: 'الاسم',
      render: (row) => row.name,
    },
    {
      key: 'link',
      header: 'الرابط',
      hideOnMobile: true,
      render: (row) => (
        <span className="link-cell" title={row.linkUrl}>
          {row.linkUrl}
        </span>
      ),
    },
    {
      key: 'order',
      header: 'الترتيب',
      hideOnMobile: true,
      render: (row) => row.sortOrder,
    },
    {
      key: 'status',
      header: 'الحالة',
      render: (row) => (
        <span className={`badge ${row.isActive ? 'ok' : ''}`}>
          {row.isActive ? 'نشط' : 'موقوف'}
        </span>
      ),
    },
    ...(canUpdate || canToggle || canDelete
      ? [
    {
      key: 'actions',
      header: '',
      className: 'col-actions',
      render: (row: LoginService) => (
        <div className="row-actions">
          {canUpdate ? (
            <IconButton label="تعديل" onClick={() => setModal(row)}>
              <IconEdit />
            </IconButton>
          ) : null}
          {canToggle ? (
            <IconButton
              label={row.isActive ? 'تعطيل' : 'تفعيل'}
              onClick={async () => {
                try {
                  await notifyMutation(
                    toast,
                    () => updateLoginService(row.id, { isActive: !row.isActive }),
                    {
                      success: row.isActive
                        ? 'تم تعطيل الخدمة'
                        : 'تم تفعيل الخدمة',
                    },
                  );
                  await reload();
                } catch {
                  // الإشعار عبر notifyMutation
                }
              }}
            >
              <IconToggle />
            </IconButton>
          ) : null}
          {canDelete ? (
            <IconButton
              label="حذف"
              tone="danger"
              onClick={async () => {
                if (!confirm('حذف الخدمة؟')) return;
                try {
                  await notifyMutation(
                    toast,
                    () => deleteLoginService(row.id),
                    { success: 'تم حذف الخدمة بنجاح' },
                  );
                  await reload();
                } catch {
                  // الإشعار عبر notifyMutation
                }
              }}
            >
              <IconTrash />
            </IconButton>
          ) : null}
        </div>
      ),
    } satisfies Column<LoginService>,
        ]
      : []),
  ];

  return (
    <>
      {error || flag.error ? (
        <div className="error">{error || flag.error}</div>
      ) : null}
      <TaskCard
        title="الخدمات"
        enabled={flag.enabled}
        actions={
          <>
            {canToggle ? (
              <CardEnableToggle
                enabled={flag.enabled}
                busy={flag.busy}
                onToggle={flag.toggle}
              />
            ) : null}
            <CopyApiIcon path={PUBLIC_LOGIN_ENDPOINTS.services} />
            {canCreate ? (
              <IconButton
                label="إضافة"
                tone="accent"
                onClick={() => setModal('new')}
              >
                <IconPlus />
              </IconButton>
            ) : null}
          </>
        }
      >
        <DataTable
          compact
          columns={columns}
          rows={items}
          rowKey={(r) => r.id}
          emptyText="لا توجد خدمات"
        />
      </TaskCard>
      {canCreate || canUpdate ? (
        <LoginServiceModal
          state={modal}
          onClose={() => setModal(null)}
          onSaved={reload}
        />
      ) : null}
    </>
  );
}
