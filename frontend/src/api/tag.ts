import { http } from './http'

export interface TagOption {
  id: number
  name: string
}

export async function listTags(): Promise<TagOption[]> {
  return (await http.get('/tag/list')) as unknown as TagOption[]
}
