import { toast } from 'sonner'

export const notify = {
  success(title: string, description: string) {
    toast.success(title, { description })
  },
  error(title: string, description: string) {
    toast.error(title, { description, duration: 8000 })
  },
  clear() {
    toast.dismiss()
  },
}
