import { useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';

export default function AuthField({ id, label, type = 'text', ...inputProps }) {
  const [visible, setVisible] = useState(false);
  const isPassword = type === 'password';

  return (
    <div className={isPassword ? 'signin-field signin-password' : 'signin-field'}>
      <input {...inputProps} id={id} type={isPassword && visible ? 'text' : type} placeholder=" " />
      <label htmlFor={id}>{label}</label>
      {isPassword && (
        <button type="button" onClick={() => setVisible(!visible)}
          aria-label={visible ? 'Hide password' : 'Show password'} aria-controls={id}>
          {visible ? <EyeOff size={18} /> : <Eye size={18} />}
        </button>
      )}
    </div>
  );
}
