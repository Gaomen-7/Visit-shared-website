import { http } from './http'

export interface DestinationOption {
  id: number
  name: string
}

export interface DestinationDetail {
  id: number
  name: string
  coverImg: string | null
  intro: string | null
}

export async function listDestinations(): Promise<DestinationOption[]> {
  return (await http.get('/destination/list')) as unknown as DestinationOption[]
}

export async function getDestination(id: number): Promise<DestinationDetail> {
  return (await http.get(`/destination/${id}`)) as unknown as DestinationDetail
}
