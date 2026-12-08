import type { Organization, OrganizationInput } from './types';
import type { OrganizationForm } from './schemas';

export function toOrganizationForm(organization: Organization): OrganizationForm {
  return {
    legalName: organization.legalName,
    displayName: organization.displayName,
    gstin: organization.gstin,
    line1: organization.address.line1,
    line2: organization.address.line2 ?? '',
    city: organization.address.city,
    pincode: organization.address.pincode,
    phone: organization.phone,
    email: organization.email,
  };
}

export function toOrganizationInput(form: OrganizationForm): OrganizationInput {
  return {
    legalName: form.legalName,
    displayName: form.displayName,
    gstin: form.gstin,
    address: {
      line1: form.line1,
      line2: form.line2 || null,
      city: form.city,
      pincode: form.pincode,
    },
    phone: form.phone,
    email: form.email,
  };
}

export const EMPTY_ORGANIZATION_FORM: OrganizationForm = {
  legalName: '',
  displayName: '',
  gstin: '',
  line1: '',
  line2: '',
  city: 'Chennai',
  pincode: '',
  phone: '+91',
  email: '',
};
