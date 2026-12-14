"use client";

import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import { useLogout, useMe } from "@/features/identity/useMe";
import { dangerButton, mainButton, outlineButton } from "@/features/ui/button";
import { loginUrl } from "@/lib/api/client";
import { formatPhone } from "@/lib/format";
import { stateName } from "@/lib/indian-states";
import { AddressForm, EMPTY_ADDRESS } from "./AddressForm";
import {
  fieldErrorsOf,
  toAddressValues,
  useAccount,
  useAddressChanges,
  useAddresses,
  useSaveAccount,
  type Address,
} from "./useAccount";
import { Loading, Spinner } from "@/features/ui/Spinner";

const MAX_ADDRESSES = 10;
const input = "min-h-11 w-full rounded-[8px] border border-line bg-page px-3 focus:border-brand focus:outline-none";

export function AccountView() {
  const { data: me } = useMe();
  const pathname = usePathname();
  const visitor = me && !me.loggedIn;

  useEffect(() => {
    if (visitor) window.location.assign(loginUrl(pathname));
  }, [visitor, pathname]);

  if (!me || visitor) return <Loading>Checking your login…</Loading>;
  return (
    <div className="flex flex-col gap-10">
      <Details />
      <Addresses />
      <Logout />
    </div>
  );
}

function Details() {
  const { data: account, isPending, isError } = useAccount();
  const save = useSaveAccount();
  const [form, setForm] = useState<{ name: string; phone: string } | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [saved, setSaved] = useState(false);

  if (isPending) return <Loading>Loading your details…</Loading>;
  if (isError || !account) return <p className="text-problem">Could not load your details. Please reload.</p>;
  const value = form ?? { name: account.name ?? "", phone: account.phone ? account.phone.replace(/^\+91/, "") : "" };

  return (
    <section aria-labelledby="details" className="max-w-xl">
      <h2 id="details" className="mb-3 text-xl font-semibold">
        Your details
      </h2>
      <form
        noValidate
        className="grid gap-3"
        onSubmit={async (e) => {
          e.preventDefault();
          setSaved(false);
          try {
            await save.mutateAsync(value);
            setErrors({});
            setForm(null);
            setSaved(true);
          } catch (err) {
            setErrors(Object.fromEntries(fieldErrorsOf(err).map((f) => [f.field, f.message])));
          }
        }}
      >
        <div>
          <label htmlFor="acc-name" className="mb-1 block text-sm font-medium">
            Name
          </label>
          <input id="acc-name" className={input} maxLength={100} value={value.name} aria-invalid={!!errors.name}
            onChange={(e) => { setForm({ ...value, name: e.target.value }); setSaved(false); }} />
          {errors.name && <p className="mt-1 text-sm text-problem">{errors.name}</p>}
        </div>
        <div>
          <label htmlFor="acc-phone" className="mb-1 block text-sm font-medium">
            Mobile number <span className="font-normal text-muted">(optional)</span>
          </label>
          <input id="acc-phone" className={input} inputMode="tel" maxLength={15} value={value.phone}
            aria-invalid={!!errors.phone} onChange={(e) => { setForm({ ...value, phone: e.target.value }); setSaved(false); }} />
          {errors.phone && <p className="mt-1 text-sm text-problem">{errors.phone}</p>}
        </div>
        <div>
          <p className="mb-1 text-sm font-medium">Email</p>
          <p className="flex min-h-11 items-center text-muted">{account.email}</p>
          <p className="text-sm text-muted">From your Google account; it cannot be changed here.</p>
        </div>
        <div className="flex items-center gap-3">
          <button type="submit" className={mainButton} disabled={save.isPending || form === null}>
            {save.isPending && <Spinner />}
            {save.isPending ? "Saving…" : "Save"}
          </button>
          <p role="status" className="text-sm text-good empty:hidden">
            {saved ? "Saved." : ""}
          </p>
          {errors.address && <p className="text-sm text-problem">{errors.address}</p>}
        </div>
      </form>
    </section>
  );
}

function AddressCard({ address }: { address: Address }) {
  const { change, remove } = useAddressChanges();
  const [editing, setEditing] = useState(false);
  const [confirming, setConfirming] = useState(false);

  if (editing) {
    return (
      <AddressForm
        title="Change address"
        submitLabel="Save address"
        showDefaultOption={!address.isDefault}
        initial={toAddressValues(address)}
        onCancel={() => setEditing(false)}
        onSave={async (value) => {
          try {
            await change.mutateAsync({ id: address.id, value });
            setEditing(false);
          } catch (e) {
            return fieldErrorsOf(e);
          }
        }}
      />
    );
  }
  return (
    <li className={`flex flex-col gap-2 rounded-[8px] border p-4 ${address.isDefault ? "border-brand bg-brand-light" : "border-line"}`}>
      <div className="flex flex-wrap items-start justify-between gap-2">
        <p className="font-semibold">{address.recipientName}</p>
        {address.isDefault && (
          <span className="rounded-full bg-brand px-2 text-sm font-medium text-white">Default</span>
        )}
      </div>
      <p className="text-sm">
        {address.line1}
        {address.line2 && `, ${address.line2}`}
        {address.landmark && `, ${address.landmark}`}
        <br />
        {address.city}, {stateName(address.state)} {address.pinCode}
      </p>
      <p className="text-sm text-muted">{formatPhone(address.phone)}</p>
      {confirming ? (
        <div role="alertdialog" aria-label="Delete this address?" className="flex flex-wrap items-center gap-2">
          <span className="text-sm">Delete this address?</span>
          <button type="button" className={`${dangerButton} border border-problem`} disabled={remove.isPending}
            onClick={() => remove.mutate(address.id)}>
            {remove.isPending && <Spinner />}
            {remove.isPending ? "Deleting…" : "Yes, delete"}
          </button>
          <button type="button" className={outlineButton} onClick={() => setConfirming(false)}>
            Keep it
          </button>
        </div>
      ) : (
        <div className="flex flex-wrap gap-2">
          <button type="button" className={outlineButton} onClick={() => setEditing(true)}>
            Edit
          </button>
          {!address.isDefault && (
            <button type="button" className={outlineButton} disabled={change.isPending}
              onClick={() => change.mutate({ id: address.id, value: { ...toAddressValues(address), isDefault: true } })}>
              {change.isPending && <Spinner />}
              Make default
            </button>
          )}
          <button type="button" className={dangerButton} onClick={() => setConfirming(true)}>
            Delete
          </button>
        </div>
      )}
    </li>
  );
}

function Addresses() {
  const { data: addresses, isPending, isError } = useAddresses();
  const { add } = useAddressChanges();
  const [adding, setAdding] = useState(false);

  return (
    <section aria-labelledby="addresses">
      <h2 id="addresses" className="mb-3 text-xl font-semibold">
        Addresses
      </h2>
      {isPending && <Loading>Loading your addresses…</Loading>}
      {isError && <p className="text-problem">Could not load your addresses. Please reload.</p>}
      {addresses && addresses.length === 0 && !adding && (
        <p className="mb-3 text-muted">No addresses yet. The first one you add becomes your default.</p>
      )}
      {addresses && addresses.length > 0 && (
        <ul className="mb-4 grid gap-3 md:grid-cols-2">
          {addresses.map((a) => (
            <AddressCard key={a.id} address={a} />
          ))}
        </ul>
      )}
      {adding ? (
        <AddressForm
          title="New address"
          submitLabel="Add address"
          showDefaultOption={!!addresses?.length}
          initial={EMPTY_ADDRESS}
          onCancel={() => setAdding(false)}
          onSave={async (value) => {
            try {
              await add.mutateAsync(value);
              setAdding(false);
            } catch (e) {
              return fieldErrorsOf(e);
            }
          }}
        />
      ) : (
        addresses &&
        (addresses.length < MAX_ADDRESSES ? (
          <button type="button" className={outlineButton} onClick={() => setAdding(true)}>
            Add an address
          </button>
        ) : (
          <p className="text-sm text-muted">You have 10 addresses, the most you can keep. Delete one to add another.</p>
        ))
      )}
    </section>
  );
}

function Logout() {
  const logout = useLogout();
  return (
    <section aria-labelledby="logout" className="flex flex-col gap-3 border-t border-line pt-6">
      <h2 id="logout" className="text-xl font-semibold">
        Logging out
      </h2>
      <div className="flex flex-wrap gap-3">
        <button type="button" className={outlineButton} disabled={logout.isPending} onClick={() => logout.mutate(false)}>
          {logout.isPending && !logout.variables && <Spinner />}
          Log out
        </button>
        <button type="button" className={dangerButton} disabled={logout.isPending} onClick={() => logout.mutate(true)}>
          {logout.isPending && logout.variables && <Spinner />}
          Log out of all devices
        </button>
      </div>
      <p className="text-sm text-muted">“Log out of all devices” also logs you out on your other phones and computers.</p>
    </section>
  );
}
