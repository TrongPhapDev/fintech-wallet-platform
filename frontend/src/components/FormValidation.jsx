import { useState } from 'react';

function messageFor(input) {
  const { validity, value, type, minLength } = input;
  const label = input.labels?.[0]?.textContent.trim().toLowerCase().replace(/\s*\(usd\)$/, '') || 'this field';
  if (validity.badInput) return 'Enter a valid number';
  if (validity.valueMissing || (input.required && type !== 'password' && !value.trim())) return 'Enter ' + label;
  if (validity.typeMismatch && type === 'email') return 'Enter a valid email address';
  if (validity.patternMismatch) return 'Enter a 6-digit PIN';
  if (value && minLength > 0 && value.length < minLength) return 'Enter at least ' + minLength + ' characters';
  if (validity.rangeUnderflow) return 'Enter an amount of at least ' + input.min;
  if (validity.stepMismatch) return 'Enter an amount with at most 2 decimal places';
  return '';
}

export function useFormValidation() {
  const [errors, setErrors] = useState({});

  function setFieldError(id, message) {
    setErrors(previous => ({ ...previous, [id]: message }));
  }

  function validate(event, additional = {}) {
    const inputs = [...event.currentTarget.elements].filter(input => input.id && input.willValidate && input.tagName === 'INPUT');
    const next = Object.fromEntries(inputs.map(input => [input.id, messageFor(input) || additional[input.id] || '']));
    setErrors(previous => ({ ...previous, ...next }));
    const firstInvalid = inputs.find(input => next[input.id]);
    firstInvalid?.focus();
    return !firstInvalid;
  }

  function field(id, hint) {
    return {
      'aria-invalid': errors[id] ? true : undefined,
      'aria-describedby': [errors[id] && id + '-error', hint].filter(Boolean).join(' ') || undefined,
      onInput: event => {
        if (errors[id]) setFieldError(id, messageFor(event.target));
      },
    };
  }

  return { errors, validate, field, setFieldError, clearErrors: () => setErrors({}) };
}

export function FieldError({ id, message }) {
  return message ? <p className="inline-field-error" id={id + '-error'} role="alert">{message}</p> : null;
}
